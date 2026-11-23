package ph.tapost.common.web;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.web.servlet.MockMvc;
import ph.tapost.common.security.SecurityConfiguration;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(SystemController.class)
@Import(SecurityConfiguration.class)
class SystemControllerTest {
    @Autowired MockMvc mvc;

    @Test void pingIsPublic() throws Exception {
        mvc.perform(get("/api/v1/system/ping"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.status").value("ok"))
            .andExpect(jsonPath("$.service").value("tapost-backend"));
    }

    @Test void unrelatedPathIsDenied() throws Exception {
        mvc.perform(get("/api/v1/private"))
            .andExpect(status().isForbidden());
    }

    @Test void unknownWriteRouteRequiresCsrf() throws Exception {
        mvc.perform(post("/api/v1/private"))
            .andExpect(status().isForbidden());
    }
}
