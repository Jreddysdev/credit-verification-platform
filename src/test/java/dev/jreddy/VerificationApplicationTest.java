package dev.jreddy;

import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.http.MediaType;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class VerificationApplicationTest {
    private final VerificationStore store = mock(VerificationStore.class);
    private final MockMvc mvc = MockMvcBuilders.standaloneSetup(new VerificationApplication(store)).build();

    @Test void acceptsSyntheticRequest() throws Exception {
        when(store.save(new VerificationApplication.Request("DEMO-1234", true)))
            .thenReturn(new VerificationApplication.Result("DEMO-1234", "DOCUMENT_PRESENT"));
        mvc.perform(post("/api/verifications").contentType(MediaType.APPLICATION_JSON)
            .content("{\"reference\":\"DEMO-1234\",\"documentPresent\":true}"))
            .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("DOCUMENT_PRESENT"));
    }

    @Test void rejectsNonDemoReference() throws Exception {
        mvc.perform(post("/api/verifications").contentType(MediaType.APPLICATION_JSON)
            .content("{\"reference\":\"INVALID\",\"documentPresent\":true}"))
            .andExpect(status().isBadRequest());
        verifyNoInteractions(store);
    }

    @Test void retrievesStoredResult() throws Exception {
        when(store.find("DEMO-1234")).thenReturn(new VerificationApplication.Result("DEMO-1234", "REVIEW_REQUIRED"));
        mvc.perform(get("/api/verifications/DEMO-1234"))
            .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("REVIEW_REQUIRED"));
    }
}
