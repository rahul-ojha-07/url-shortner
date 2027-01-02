package in.rahulojha.urlshortner.config;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("docs")
class OpenApiTest {
    @Autowired MockMvc mvc;

    @Test
    void describesPublicAndOwnerOperations() throws Exception {
        mvc.perform(get("/swagger-ui/index.html")).andExpect(status().isOk());
        mvc.perform(get("/v3/api-docs")).andExpect(status().isOk())
                .andExpect(jsonPath("$.components.securitySchemes.bearer.scheme").value("bearer"))
                .andExpect(jsonPath("$.components.schemas.ShortenRequest.required[0]").value("url"))
                .andExpect(jsonPath("$.components.schemas.ApiError.properties.fields").exists())
                .andExpect(jsonPath("$.paths['/api/auth/authenticate'].post.requestBody").exists())
                .andExpect(jsonPath("$.paths['/api/auth/register'].post.requestBody").exists())
                .andExpect(jsonPath("$.paths['/api/shorten'].post.security[1]").isEmpty())
                .andExpect(jsonPath("$.paths['/api/shorten'].post.responses['409'].content['application/json'].schema['$ref']")
                        .value("#/components/schemas/ApiError"))
                .andExpect(jsonPath("$.paths['/api/my-urls'].get.security[0].bearer").isArray())
                .andExpect(jsonPath("$.paths['/api/my-urls/{shortKey}'].patch.responses['204']").exists())
                .andExpect(jsonPath("$.paths['/api/analytics/{shortKey}'].get.security[0].bearer").isArray())
                .andExpect(jsonPath("$.paths['/{shortKey}'].get.responses['302'].headers.Location").exists())
                .andExpect(jsonPath("$.paths['/{shortKey}'].get.responses['404']").exists())
                .andExpect(jsonPath("$.paths['/{shortKey}'].get.responses['410']").exists());
    }
}
