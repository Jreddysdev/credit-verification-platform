package dev.jreddy;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.web.bind.annotation.*;

@SpringBootApplication
@RestController
public class VerificationApplication {
    private final VerificationStore store;
    public VerificationApplication(VerificationStore store) { this.store = store; }
    public static void main(String[] args) { SpringApplication.run(VerificationApplication.class, args); }

    public record Request(@NotBlank @Pattern(regexp="DEMO-[A-Z0-9]{4,20}") String reference, @NotNull Boolean documentPresent) {}
    public record Result(String reference, String status) {}

    @PostMapping("/api/verifications")
    public Result verify(@Valid @RequestBody Request request) { return store.save(request); }

    @GetMapping("/api/verifications/{reference}")
    public Result find(@PathVariable String reference) { return store.find(reference); }
}
