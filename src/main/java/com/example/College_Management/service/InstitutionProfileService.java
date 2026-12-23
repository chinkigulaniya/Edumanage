package com.example.College_Management.service;

import com.example.College_Management.entity.InstitutionProfile;
import com.example.College_Management.repository.InstitutionProfileRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Loads and updates persistent institutional branding (school name, affiliation,
 * address, and uploaded school/college logo) used on certificates and marksheets.
 */
@Service
public class InstitutionProfileService {

    private final InstitutionProfileRepository profileRepo;

    @Autowired
    public InstitutionProfileService(InstitutionProfileRepository profileRepo) {
        this.profileRepo = profileRepo;
    }

    @Transactional(readOnly = true)
    public Map<String, Object> getProfileDto() {
        InstitutionProfile p = profileRepo.findAll().stream().findFirst().orElse(null);
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("schoolName", p != null && notBlank(p.getSchoolName()) ? p.getSchoolName() : CertificateService.DEFAULT_SCHOOL_NAME);
        m.put("schoolAffiliation", p != null && notBlank(p.getSchoolAffiliation()) ? p.getSchoolAffiliation() : CertificateService.DEFAULT_SCHOOL_AFFILIATION);
        m.put("schoolAddress", p != null && notBlank(p.getSchoolAddress()) ? p.getSchoolAddress() : CertificateService.DEFAULT_SCHOOL_ADDRESS);
        m.put("logoUrl", p != null && p.getLogoUrl() != null ? p.getLogoUrl() : "");
        return m;
    }

    @Transactional
    public Map<String, Object> saveProfile(Map<String, Object> body, String updatedBy) {
        InstitutionProfile profile = profileRepo.findAll().stream().findFirst().orElseGet(InstitutionProfile::new);
        String name = str(body != null ? body.get("schoolName") : null);
        String aff = str(body != null ? body.get("schoolAffiliation") : null);
        String addr = str(body != null ? body.get("schoolAddress") : null);
        String logo = str(body != null ? body.get("logoUrl") : null);

        profile.setSchoolName(!name.isEmpty() ? name : CertificateService.DEFAULT_SCHOOL_NAME);
        if (body != null && body.containsKey("schoolAffiliation")) profile.setSchoolAffiliation(aff);
        else if (profile.getSchoolAffiliation() == null) profile.setSchoolAffiliation(CertificateService.DEFAULT_SCHOOL_AFFILIATION);

        if (body != null && body.containsKey("schoolAddress")) profile.setSchoolAddress(addr);
        else if (profile.getSchoolAddress() == null) profile.setSchoolAddress(CertificateService.DEFAULT_SCHOOL_ADDRESS);

        if (body != null && body.containsKey("logoUrl")) {
            validateLogoUrl(logo);
            profile.setLogoUrl(logo);
        }
        profile.setUpdatedBy(updatedBy != null ? updatedBy : "Administrator");
        profileRepo.save(profile);
        return getProfileDto();
    }

    private static void validateLogoUrl(String logo) {
        if (logo == null || logo.isEmpty()) return;
        String lower = logo.toLowerCase();
        boolean valid = lower.startsWith("data:image/")
                || lower.startsWith("http://")
                || lower.startsWith("https://")
                || lower.startsWith("/");
        if (!valid) {
            throw new IllegalArgumentException("Logo must be an uploaded image or valid http(s) URL.");
        }
        if (logo.length() > 1_200_000) {
            throw new IllegalArgumentException("Logo image is too large; please choose a smaller image.");
        }
    }

    private static boolean notBlank(String s) {
        return s != null && !s.isBlank();
    }

    private static String str(Object o) {
        return o == null ? "" : o.toString().trim();
    }
}
