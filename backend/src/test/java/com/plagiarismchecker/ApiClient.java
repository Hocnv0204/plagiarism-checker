package com.plagiarismchecker;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.util.Map;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Small helper for the integration tests: submit text, wait for the check, read the report. */
final class ApiClient {

    private final MockMvc mvc;
    private final ObjectMapper json = new ObjectMapper();

    ApiClient(MockMvc mvc) {
        this.mvc = mvc;
    }

    long submit(String title, String text, Map<String, String> params) throws Exception {
        MockHttpServletRequestBuilder req = multipart("/api/documents").param("title", title).param("text", text);
        params.forEach(req::param);
        String body = mvc.perform(req).andExpect(status().isAccepted()).andReturn().getResponse().getContentAsString();
        return json.readTree(body).get("id").asLong();
    }

    JsonNode waitUntilDone(long id) throws Exception {
        for (int i = 0; i < 600; i++) {
            JsonNode doc = json.readTree(mvc.perform(get("/api/documents/" + id))
                    .andReturn().getResponse().getContentAsString());
            String s = doc.get("status").asText();
            if (s.equals("DONE") || s.equals("FAILED")) {
                return doc;
            }
            Thread.sleep(100);
        }
        throw new AssertionError("Document " + id + " did not finish");
    }

    JsonNode report(long id, String query) throws Exception {
        return json.readTree(mvc.perform(get("/api/documents/" + id + "/report" + query))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
    }
}
