package com.example.documentqa;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.io.IOException;
import java.nio.charset.StandardCharsets;

import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

// MockMvc straight to the controller (no Tomcat), with a real DocumentService, the
// in-memory store and a fake embedder, as in QuestionControllerTest
class DocumentControllerTest {

    // \\n in Java becomes \n in the JSON, which is a line break in the content
    private static final String UPLOAD = "{\"name\":\"remote_work_policy.txt\","
            + "\"content\":\"Staff may work from home 2 days a week.\\n\\nAsk your line manager first.\"}";

    private static MockMvc mvcWith(EmbeddingModel model) {
        DocumentService service = new DocumentService(new TextSplitter(120, 20),
                new SemanticSearchService(model, new InMemoryVectorStore()));
        return MockMvcBuilders.standaloneSetup(new DocumentController(service)).build();
    }

    private final MockMvc mvc = mvcWith(new FakeEmbeddingModel()
            .with("Staff may work from home 2 days a week.", 1, 0)
            .with("Ask your line manager first.", 0, 1));

    private static ResultActions upload(MockMvc mvc, String json) throws Exception {
        return mvc.perform(post("/documents").contentType(MediaType.APPLICATION_JSON).content(json));
    }

    @Test
    void uploadSaysHowManyChunksAreSearchable() throws Exception {
        String json = upload(mvc, UPLOAD).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);

        assertTrue(json.contains("\"chunks\":2"), json);
    }

    @Test
    void badNameIsABadRequest() throws Exception {
        upload(mvc, "{\"name\":\"../secret.txt\",\"content\":\"text\"}").andExpect(status().isBadRequest());
    }

    @Test
    void deleteGives204ThenNotFound() throws Exception {
        upload(mvc, UPLOAD).andExpect(status().isOk());

        mvc.perform(delete("/documents/remote_work_policy.txt")).andExpect(status().isNoContent());
        // Already gone
        mvc.perform(delete("/documents/remote_work_policy.txt")).andExpect(status().isNotFound());
    }

    @Test
    void embedderUnreachableIsServiceUnavailable() throws Exception {
        MockMvc down = mvcWith(text -> { throw new IOException("connection refused"); });

        upload(down, UPLOAD).andExpect(status().isServiceUnavailable());
    }

    @Test
    void badlyWrittenGroupIsABadRequest() throws Exception {
        upload(mvc, "{\"name\":\"finance_rules.txt\",\"content\":\"Staff may work from home 2 days a week.\","
                + "\"group\":\"finance\"}").andExpect(status().isBadRequest());
    }
}