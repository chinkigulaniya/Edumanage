package com.example.College_Management.service;

import com.example.College_Management.entity.*;
import com.example.College_Management.repository.*;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.*;
import java.util.function.Supplier;

/**
 * Safely migrates legacy College-era PostgreSQL constraints/columns and existing Student/Attendance/Assignment
 * records into a default "Test Class" (Section A) SchoolClass so existing data continues to function cleanly.
 */
@Component
@Order(1)
public class SchoolSchemaMigrationService implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(SchoolSchemaMigrationService.class);

    private final JdbcTemplate jdbcTemplate;
    private final SubjectRepository subjectRepo;
    private final SchoolClassRepository schoolClassRepo;
    private final StudentRepository studentRepo;
    private final TeacherRepository teacherRepo;

    @Autowired(required = false)
    private PlatformTransactionManager transactionManager;

    public SchoolSchemaMigrationService(JdbcTemplate jdbcTemplate,
                                        SubjectRepository subjectRepo,
                                        SchoolClassRepository schoolClassRepo,
                                        StudentRepository studentRepo,
                                        TeacherRepository teacherRepo) {
        this.jdbcTemplate = jdbcTemplate;
        this.subjectRepo = subjectRepo;
        this.schoolClassRepo = schoolClassRepo;
        this.studentRepo = studentRepo;
        this.teacherRepo = teacherRepo;
    }

    @Override
    public void run(ApplicationArguments args) {
        // NOTE: Do NOT wrap the entire runner in @Transactional — in PostgreSQL, a single failed legacy DDL/SQL
        // marks the active transaction aborted ("current transaction is aborted, commands ignored until end of
        // transaction block") and crashes subsequent statements on a fresh database.
        try {
            relaxLegacyPostgresConstraints();
        } catch (Exception e) {
            log.warn("Legacy PostgreSQL constraint relaxation skipped/incomplete: {}", e.getMessage());
        }

        try {
            runInTransaction(() -> {
                seedDefaultSubjects();
                return null;
            });
        } catch (Exception e) {
            log.warn("Default subject seeding step failed cleanly on startup: {}", e.getMessage());
        }

        SchoolClass testClass = null;
        try {
            testClass = runInTransaction(this::ensureTestClassExists);
        } catch (Exception e) {
            log.warn("Ensure default Test Class step failed cleanly on startup: {}", e.getMessage());
        }

        if (testClass != null) {
            final Long testClassId = testClass.getId();
            try {
                runInTransaction(() -> {
                    migrateExistingDataToTestClass(testClassId);
                    return null;
                });
            } catch (Exception e) {
                log.warn("Legacy student data migration skipped: {}", e.getMessage());
            }

            try {
                runJdbcUpdateSafely("UPDATE attendance SET school_class_id = ? WHERE school_class_id IS NULL", testClassId);
            } catch (Exception e) {
                log.warn("Attendance school_class_id backfill skipped: {}", e.getMessage());
            }

            try {
                runJdbcUpdateSafely("UPDATE assignments SET school_class_id = ? WHERE school_class_id IS NULL", testClassId);
            } catch (Exception e) {
                log.warn("Assignments school_class_id backfill skipped: {}", e.getMessage());
            }
        }
    }

    private void relaxLegacyPostgresConstraints() {
        List<String> ddlStatements = List.of(
                "ALTER TABLE IF EXISTS attendance DROP CONSTRAINT IF EXISTS uk_attendance_student_course_date_period",
                "ALTER TABLE IF EXISTS attendance ALTER COLUMN course_id DROP NOT NULL",
                "ALTER TABLE IF EXISTS attendance DROP CONSTRAINT IF EXISTS attendance_status_check",
                "ALTER TABLE IF EXISTS attendance ADD CONSTRAINT attendance_status_check CHECK (status IN ('PRESENT','ABSENT','LATE','LEAVE'))",
                "ALTER TABLE IF EXISTS assignment_submissions DROP CONSTRAINT IF EXISTS assignment_submissions_status_check",
                "ALTER TABLE IF EXISTS assignment_submissions ADD CONSTRAINT assignment_submissions_status_check CHECK (status IN ('PENDING','SUBMITTED','GRADED','LATE','NOT_SUBMITTED'))",
                "ALTER TABLE IF EXISTS students ALTER COLUMN course DROP NOT NULL",
                "ALTER TABLE IF EXISTS students ALTER COLUMN semester DROP NOT NULL",
                "UPDATE notifications SET is_active = true WHERE is_active IS NULL",
                "UPDATE notifications SET target_role = 'ALL' WHERE (target_role IS NULL OR TRIM(target_role) = '') AND UPPER(COALESCE(target_audience, '')) = 'ALL'",
                "UPDATE notifications SET target_role = 'STUDENT' WHERE (target_role IS NULL OR TRIM(target_role) = '') AND UPPER(COALESCE(target_audience, '')) IN ('ALL_STUDENTS','STUDENTS','CLASS_SECTION','COURSE','SPECIFIC_STUDENT','MY_STUDENTS')",
                "UPDATE notifications SET target_role = 'TEACHER' WHERE (target_role IS NULL OR TRIM(target_role) = '') AND UPPER(COALESCE(target_audience, '')) IN ('ALL_TEACHERS','TEACHERS','SPECIFIC_TEACHER')",
                "UPDATE students SET status = 'ACTIVE' WHERE status IS NULL",
                "UPDATE teachers SET status = 'ACTIVE' WHERE status IS NULL"
        );
        for (String sql : ddlStatements) {
            try {
                runJdbcExecuteSafely(sql);
            } catch (Exception e) {
                log.warn("Schema migration step skipped ({}): {}", sql, e.getMessage());
            }
        }

        // Drop legacy FKs pointing to `courses` table so SchoolClass can replace Course cleanly
        List<Map<String, Object>> fks = Collections.emptyList();
        try {
            fks = jdbcTemplate.queryForList("""
                SELECT tc.table_name, tc.constraint_name
                FROM information_schema.table_constraints tc
                JOIN information_schema.constraint_column_usage ccu
                  ON tc.constraint_name = ccu.constraint_name
                WHERE tc.constraint_type = 'FOREIGN KEY'
                  AND ccu.table_name = 'courses'
                  AND tc.table_name IN ('attendance', 'assignments', 'subjects')
            """);
        } catch (Exception e) {
            log.warn("Legacy foreign-key inspection skipped: {}", e.getMessage());
        }

        for (Map<String, Object> fk : fks) {
            String dropSql = null;
            try {
                String tbl = String.valueOf(fk.get("table_name"));
                String con = String.valueOf(fk.get("constraint_name"));
                dropSql = "ALTER TABLE \"" + tbl + "\" DROP CONSTRAINT IF EXISTS \"" + con + "\"";
                runJdbcExecuteSafely(dropSql);
            } catch (Exception e) {
                log.warn("Legacy foreign-key drop skipped ({}): {}", dropSql, e.getMessage());
            }
        }
    }

    private void runJdbcExecuteSafely(String sql) {
        if (transactionManager != null) {
            TransactionTemplate tx = new TransactionTemplate(transactionManager);
            tx.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
            tx.execute(status -> {
                jdbcTemplate.execute(sql);
                return null;
            });
        } else {
            jdbcTemplate.execute(sql);
        }
    }

    private void runJdbcUpdateSafely(String sql, Object... args) {
        if (transactionManager != null) {
            TransactionTemplate tx = new TransactionTemplate(transactionManager);
            tx.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
            tx.execute(status -> {
                jdbcTemplate.update(sql, args);
                return null;
            });
        } else {
            jdbcTemplate.update(sql, args);
        }
    }

    private <T> T runInTransaction(Supplier<T> work) {
        if (transactionManager != null) {
            TransactionTemplate tx = new TransactionTemplate(transactionManager);
            return tx.execute(status -> work.get());
        }
        return work.get();
    }

    private void seedDefaultSubjects() {
        List<String[]> defaults = List.of(
                new String[]{"MATH", "Mathematics", "Core school mathematics"},
                new String[]{"SCI", "Science", "General school science"},
                new String[]{"ENG", "English", "English language and literature"},
                new String[]{"HIN", "Hindi", "Hindi language and literature"},
                new String[]{"COMP", "Computer", "Computer science and IT"}
        );
        if (subjectRepo.count() == 0) {
            for (String[] item : defaults) {
                Subject s = new Subject();
                s.setSubjectCode(item[0]);
                s.setSubjectName(item[1]);
                s.setDescription(item[2]);
                s.setActive(true);
                subjectRepo.save(s);
            }
            log.info("Seeded default standalone Subject Master records.");
        } else {
            // Normalize legacy null active/subjectName values if any
            for (Subject s : subjectRepo.findAll()) {
                boolean changed = false;
                if (s.getSubjectName() == null || s.getSubjectName().isBlank()) {
                    s.setSubjectName(s.getSubjectCode() != null ? s.getSubjectCode() : "General Subject");
                    changed = true;
                }
                if (changed) subjectRepo.save(s);
            }
        }
    }

    private SchoolClass ensureTestClassExists() {
        Optional<SchoolClass> existing = schoolClassRepo.findByClassNameAndSectionIgnoreCase("Test Class", "A");
        if (existing.isPresent()) {
            SchoolClass sc = existing.get();
            if (sc.getSubjects() == null || sc.getSubjects().isEmpty()) {
                sc.setSubjects(new LinkedHashSet<>(subjectRepo.findByActiveTrueOrderBySubjectNameAsc()));
                sc = schoolClassRepo.save(sc);
            }
            return sc;
        }

        SchoolClass testClass = new SchoolClass();
        testClass.setClassName("Test Class");
        testClass.setSection("A");
        testClass.setClassCode("TEST-A");
        testClass.setDescription("Default migrated class for existing legacy student & academic records");
        testClass.setActive(true);
        List<Teacher> teachers = teacherRepo.findAll();
        if (!teachers.isEmpty()) {
            testClass.setClassTeacher(teachers.get(0));
        }
        testClass.setSubjects(new LinkedHashSet<>(subjectRepo.findByActiveTrueOrderBySubjectNameAsc()));
        SchoolClass saved = schoolClassRepo.save(testClass);
        log.info("Created default Test Class (Section A) with id={} for legacy migration.", saved.getId());
        return saved;
    }

    private void migrateExistingDataToTestClass(Long testClassId) {
        if (testClassId == null) return;
        SchoolClass testClass = schoolClassRepo.findByIdWithRelations(testClassId).orElse(null);
        if (testClass == null) return;

        List<String> testSubjects = testClass.getSubjects().stream()
                .map(Subject::getSubjectName)
                .filter(Objects::nonNull)
                .toList();

        List<Student> allStudents = studentRepo.findAll();
        int migratedStudents = 0;
        for (Student s : allStudents) {
            boolean needsClass = (s.getClassName() == null || s.getClassName().isBlank() || s.getSchoolClass() == null);
            if (needsClass) {
                if (s.getClassName() == null || s.getClassName().isBlank()) {
                    s.setClassName(testClass.getClassName());
                }
                if (s.getSection() == null || s.getSection().isBlank()) {
                    s.setSection(testClass.getSection());
                }
                SchoolClass targetClass = schoolClassRepo
                        .findByClassNameAndSectionIgnoreCase(s.getClassName(), s.getSection())
                        .orElse(testClass);
                s.setSchoolClass(targetClass);
                if (s.getTeacher() == null && targetClass.getClassTeacher() != null) {
                    s.setTeacher(targetClass.getClassTeacher());
                }
                Set<String> mergedSubjects = new LinkedHashSet<>();
                for (Subject subj : targetClass.getSubjects()) {
                    if (subj.getSubjectName() != null) mergedSubjects.add(subj.getSubjectName());
                }
                if (mergedSubjects.isEmpty()) mergedSubjects.addAll(testSubjects);
                s.setSubjects(new ArrayList<>(mergedSubjects));
                studentRepo.save(s);
                migratedStudents++;
            }
        }
        if (migratedStudents > 0) {
            log.info("Migrated {} existing student(s) into Test Class (Section A).", migratedStudents);
        }
    }
}
