package dev.jreddy;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.server.ResponseStatusException;
import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
class VerificationStoreIT {
    @Autowired VerificationStore store;
    @Autowired JdbcTemplate jdbc;

    @BeforeEach void clean() {
        jdbc.update("DELETE FROM verification_outbox WHERE reference LIKE 'DEMO-IT%'");
        jdbc.update("DELETE FROM verifications WHERE reference LIKE 'DEMO-IT%'");
    }

    @Test void persistsAndRetrieves() {
        var request = new VerificationApplication.Request("DEMO-IT001", true);
        assertEquals("DOCUMENT_PRESENT", store.save(request).status());
        assertEquals(store.save(request), store.find(request.reference()));
    }

    @Test void retryDoesNotDuplicate() {
        var request = new VerificationApplication.Request("DEMO-IT002", false);
        assertEquals(store.save(request), store.save(request));
        assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM verifications WHERE reference = ?", Integer.class, request.reference()));
    }

    @Test void conflictingRetryPreservesOriginal() {
        store.save(new VerificationApplication.Request("DEMO-IT003", true));
        var ex = assertThrows(ResponseStatusException.class,
            () -> store.save(new VerificationApplication.Request("DEMO-IT003", false)));
        assertEquals(409, ex.getStatusCode().value());
        assertEquals("DOCUMENT_PRESENT", store.find("DEMO-IT003").status());
    }

    @Test void retryCreatesOnlyOneOutboxEvent() {
        var request = new VerificationApplication.Request("DEMO-IT005", true);
        store.save(request);
        store.save(request);
        assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM verification_outbox WHERE reference = ?", Integer.class, request.reference()));
    }

    @Test void unknownReferenceReturnsNotFound() {
        var ex = assertThrows(ResponseStatusException.class, () -> store.find("DEMO-IT004"));
        assertEquals(404, ex.getStatusCode().value());
    }
}
