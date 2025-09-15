import edu.yu.cs.com1320.project.stage6.Document;
import edu.yu.cs.com1320.project.stage6.DocumentStore;
import edu.yu.cs.com1320.project.stage6.impl.DocumentStoreImpl;
import org.junit.jupiter.api.*;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.net.URI;
import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.*;

public class idk {

    DocumentStore store;

    @BeforeEach
    public void setUp() {
        store = new DocumentStoreImpl();
        store.setMaxDocumentCount(2);
    }

    private URI uri(int i) {
        return URI.create("http://edu.yu.cs/doc" + i);
    }

    private ByteArrayInputStream stream(String s) {
        return new ByteArrayInputStream(s.getBytes(StandardCharsets.UTF_8));
    }

    @Test
    public void testEvictAndThrowOnAccess() throws IOException {
        try {
            store.put(stream("doc1"), uri(1), DocumentStore.DocumentFormat.TXT);
            store.put(stream("doc2"), uri(2), DocumentStore.DocumentFormat.TXT);
            store.put(stream("doc3"), uri(3), DocumentStore.DocumentFormat.TXT); // should evict doc1

            store.get(uri(1)); // trigger loading from disk and updating lastUseTime
            fail("Expected exception when accessing evicted doc without reinitializing time entry");
        } catch (NullPointerException e) {
            System.out.println("Caught expected NPE at get(uri1): " + e.getMessage());
            assertTrue(e.getMessage().contains("setLastUseTime") || e instanceof NullPointerException);
        }
    }

    @Test
    public void testEvictThenRestoreThenAccess() {
        try {
            store.put(stream("doc1"), uri(1), DocumentStore.DocumentFormat.TXT);
            store.put(stream("doc2"), uri(2), DocumentStore.DocumentFormat.TXT);
            store.put(stream("doc3"), uri(3), DocumentStore.DocumentFormat.TXT); // evicts doc1

            // Delete doc2 to free space
            store.delete(uri(2));

            // Now accessing doc1 causes it to be deserialized and reinserted
            String text = store.get(uri(1)).getDocumentTxt();
            assertEquals("doc1", text);
        } catch (Exception e) {
            e.printStackTrace();
            fail("Unexpected exception: " + e);
        }
    }

    @Test
    public void testEvictAndUndoAccessedDoc() throws IOException {
        try {
            store.put(stream("docA"), uri(10), DocumentStore.DocumentFormat.TXT);
            store.put(stream("docB"), uri(20), DocumentStore.DocumentFormat.TXT);
            store.put(stream("docC"), uri(30), DocumentStore.DocumentFormat.TXT); // evicts docA

            store.delete(uri(20)); // only docC is in memory

            // Now undo delete: this causes docB to reenter memory
            store.undo();

            // Now docA must be evicted again, and heap must update
            store.get(uri(10));
            fail("Expected exception due to missing UriAndTime entry for docA");
        } catch (NullPointerException e) {
            System.out.println("Expected NPE: " + e.getMessage());
            assertTrue(e.getMessage().contains("setLastUseTime") || e instanceof NullPointerException);
        }
    }

    @Test
    public void testHeapAndTimeRebuildAfterEviction() {
        try {
            store.put(stream("first"), uri(1), DocumentStore.DocumentFormat.TXT);
            store.put(stream("second"), uri(2), DocumentStore.DocumentFormat.TXT);
            store.setMaxDocumentCount(1); // triggers eviction of second or first

            store.get(uri(1)); // bring back evicted doc
            store.get(uri(2)); // reaccess remaining one
        } catch (Exception e) {
            e.printStackTrace();
            fail("Exception occurred while juggling heap/timeMap: " + e);
        }
    }
}
