package com.example.College_Management;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class CollegeManagementApplicationTests {

	@Autowired
	private MockMvc mockMvc;

	@Test
	@WithMockUser(username = "ADM001", roles = "ADMIN")
	void contextLoadsAndAdminPeopleAndAcademicsRoutesRenderCleanly() throws Exception {
		mockMvc.perform(get("/admin/dashboard"))
				.andExpect(status().isOk())
				.andExpect(content().string(not(containsString("<a href=\"#\""))));

		for (String route : new String[]{
				"/admin/teachers/list",
				"/admin/students/list",
				"/admin/students/add",
				"/admin/teachers/add",
				"/admin/classes",
				"/admin/attendance",
				"/admin/gradebook",
				"/leaves/fragment",
				"/talent/fragment",
				"/library/fragment",
				"/marksheets/fragment",
				"/admin/certificates/fragment",
				"/admin/archives/fragment",
				"/admin/notifications/post",
				"/admin/notifications/inbox"
		}) {
			mockMvc.perform(get(route))
					.andExpect(status().isOk());
		}
	}

	@Test
	void publicFaviconAndBrandLogoAssetsAreServedWithoutAuthentication() throws Exception {
		mockMvc.perform(get("/login"))
				.andExpect(status().isOk())
				.andExpect(content().string(containsString("/images/edumanage-logo.svg")))
				.andExpect(content().string(containsString("/favicon.ico")));

		for (String asset : new String[]{
				"/favicon.ico",
				"/images/edumanage-logo.svg",
				"/images/edumanage-icon-32.png",
				"/images/edumanage-logo.png"
		}) {
			mockMvc.perform(get(asset))
					.andExpect(status().isOk());
		}
	}

}
