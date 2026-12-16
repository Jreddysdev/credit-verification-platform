package dev.jreddy;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
class VerificationApplicationTest {
 @Test void documentPresent(){ assertEquals("DOCUMENT_PRESENT",new VerificationApplication().verify(new VerificationApplication.Request("DEMO-1234",true)).status()); }
 @Test void missingDocument(){ assertEquals("REVIEW_REQUIRED",new VerificationApplication().verify(new VerificationApplication.Request("DEMO-1234",false)).status()); }
}
