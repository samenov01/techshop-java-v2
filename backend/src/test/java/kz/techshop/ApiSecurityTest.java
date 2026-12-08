package kz.techshop;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import tools.jackson.databind.json.JsonMapper;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/** REST layer: roles, status codes and validation messages. */
@SpringBootTest
@AutoConfigureMockMvc
class ApiSecurityTest {
    @Autowired MockMvc mvc;
    @Autowired JsonMapper json;

    private String login(String email, String password) throws Exception {
        String body = mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\",\"password\":\"" + password + "\"}"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        return json.readTree(body).get("token").asString();
    }

    private String registerCustomer() throws Exception {
        String email = "api" + System.nanoTime() + "@example.com";
        mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Api\",\"phone\":\"+7 701 111 22 33\",\"email\":\"" + email + "\",\"password\":\"Password1\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.user.role").value("customer"));
        return login(email, "Password1");
    }

    @Test
    void catalogIsPublic() throws Exception {
        mvc.perform(get("/api/catalog/products").param("category", "mice").param("sort", "priceAsc"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].category").value("mice"));
    }

    @Test
    void adminApiNeedsAToken() throws Exception {
        mvc.perform(get("/api/admin/dashboard")).andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error").value("loginRequired"));
    }

    @Test
    void customerCannotOpenTheAdminPanel() throws Exception {
        String token = registerCustomer();
        mvc.perform(get("/api/admin/dashboard").header("Authorization", "Bearer " + token))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.error").value("adminOnly"));
    }

    @Test
    void adminSeesSalesStatistics() throws Exception {
        String token = login("admin@techshop.local", "Admin12345");
        mvc.perform(get("/api/admin/dashboard").param("period", "all").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.money.revenue").isNumber())
                .andExpect(jsonPath("$.series").isArray());
    }

    @Test
    void wrongPasswordGives401() throws Exception {
        mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"admin@techshop.local\",\"password\":\"wrong-password\"}"))
                .andExpect(status().isUnauthorized()).andExpect(jsonPath("$.error").value("invalidLogin"));
    }

    @Test
    void invalidRegistrationListsTheFields() throws Exception {
        mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"\",\"phone\":\"1\",\"email\":\"not-an-email\",\"password\":\"123\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("validation"))
                .andExpect(jsonPath("$.fields.email").exists())
                .andExpect(jsonPath("$.fields.password").exists());
    }

    @Test
    void unknownProductGives404() throws Exception {
        mvc.perform(get("/api/catalog/products/999999")).andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error").value("unavailable"));
    }

    @Test
    void guestCartWorksWithADeviceId() throws Exception {
        mvc.perform(post("/api/cart").header("X-Guest-Id", "guest-test-0000000000001").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"productId\":1,\"quantity\":1}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.count").value(1));
        mvc.perform(post("/api/orders").header("X-Guest-Id", "guest-test-0000000000001").contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isUnauthorized());
    }
}
