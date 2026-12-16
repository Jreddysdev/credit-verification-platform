package dev.jreddy;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.http.HttpStatus;

@Repository
public class VerificationStore {
    private final JdbcTemplate jdbc;
    public VerificationStore(JdbcTemplate jdbc) { this.jdbc = jdbc; }

    @Transactional
    public VerificationApplication.Result save(VerificationApplication.Request request) {
        String status = request.documentPresent() ? "DOCUMENT_PRESENT" : "REVIEW_REQUIRED";
        int inserted = jdbc.update("""
            INSERT INTO verifications(reference, document_present, status)
            VALUES (?, ?, ?) ON CONFLICT (reference) DO NOTHING
            """, request.reference(), request.documentPresent(), status);
        if (inserted == 1) {
            jdbc.update("INSERT INTO verification_outbox(event_id, reference, status) VALUES (?, ?, ?)", java.util.UUID.randomUUID(), request.reference(), status);
        }
        var stored = jdbc.queryForObject(
            "SELECT reference, document_present, status FROM verifications WHERE reference = ?",
            (rs, row) -> new Stored(rs.getString("reference"), rs.getBoolean("document_present"), rs.getString("status")),
            request.reference());
        if (stored == null || stored.documentPresent() != request.documentPresent()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Reference already used with different input");
        }
        return new VerificationApplication.Result(stored.reference(), stored.status());
    }

    public VerificationApplication.Result find(String reference) {
        return jdbc.query("SELECT reference, status FROM verifications WHERE reference = ?",
            (rs, row) -> new VerificationApplication.Result(rs.getString("reference"), rs.getString("status")), reference)
            .stream().findFirst().orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Reference not found"));
    }

    private record Stored(String reference, boolean documentPresent, String status) {}
}
