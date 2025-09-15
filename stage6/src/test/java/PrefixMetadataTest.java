
import edu.yu.cs.com1320.project.stage6.Document;
import edu.yu.cs.com1320.project.stage6.DocumentStore;
import edu.yu.cs.com1320.project.stage6.impl.DocumentStoreImpl;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.net.URI;
import java.util.List;
import java.util.Map;
import java.util.Set;
import static org.junit.jupiter.api.Assertions.*;

public class PrefixMetadataTest {
    private DocumentStore store;
    private URI doc1, doc2, doc3, doc4;

    @BeforeEach
    void setup() throws IOException {
        store = new DocumentStoreImpl();

        // Define URIs
        doc1 = URI.create("http://doc1");
        doc2 = URI.create("http://doc2");
        doc3 = URI.create("http://doc3");
        doc4 = URI.create("http://doc4");

        // Insert sample documents
        store.put(new ByteArrayInputStream("apple banana cherry".getBytes()), doc1, DocumentStore.DocumentFormat.TXT);
        store.put(new ByteArrayInputStream("apple orange grape".getBytes()), doc2, DocumentStore.DocumentFormat.TXT);
        store.put(new ByteArrayInputStream("blueberry banana kiwi".getBytes()), doc3, DocumentStore.DocumentFormat.TXT);
        store.put(new ByteArrayInputStream("applesauce apricot almond".getBytes()), doc4, DocumentStore.DocumentFormat.TXT);

        // Set metadata
        store.setMetadata(doc1, "category", "fruit");
        store.setMetadata(doc2, "category", "citrus");
        store.setMetadata(doc3, "category", "berry");
        store.setMetadata(doc4, "category", "fruit");
    }

    @Test
    void testSearchByPrefixAndMetadata() throws IOException {
        // Search for documents with words starting with "app" and metadata category="fruit"
        List<Document> results = store.searchByPrefixAndMetadata("app", Map.of("category", "fruit"));

        // Ensure doc1 and doc4 match
        assertEquals(2, results.size());
        assertTrue(results.stream().anyMatch(doc -> doc.getKey().equals(doc1)));
        assertTrue(results.stream().anyMatch(doc -> doc.getKey().equals(doc4)));

        // Ensure doc2 (wrong metadata) and doc3 (wrong text) are not included
        assertFalse(results.stream().anyMatch(doc -> doc.getKey().equals(doc2)));
        assertFalse(results.stream().anyMatch(doc -> doc.getKey().equals(doc3)));
    }

    @Test
    void testSearchByPrefixAndMetadata_NoMatches() throws IOException {
        // Search for documents with words starting with "xyz" (which doesn't exist)
        List<Document> results = store.searchByPrefixAndMetadata("xyz", Map.of("category", "fruit"));
        assertTrue(results.isEmpty());

        // Search for prefix "apple" but with non-matching metadata
        List<Document> results2 = store.searchByPrefixAndMetadata("apple", Map.of("category", "meat"));
        assertTrue(results2.isEmpty());
    }

    @Test
    void testDeleteAllWithPrefixAndMetadata() throws IOException {
        // Delete all documents where text starts with "app" AND metadata category="fruit"
        Set<URI> deletedDocs = store.deleteAllWithPrefixAndMetadata("app", Map.of("category", "fruit"));

        // Ensure doc1 and doc4 are deleted
        assertEquals(2, deletedDocs.size());
        assertTrue(deletedDocs.contains(doc1));
        assertTrue(deletedDocs.contains(doc4));

        // Ensure doc2 (wrong metadata) and doc3 (wrong text) remain
        assertNotNull(store.get(doc2));
        assertNotNull(store.get(doc3));

        // Ensure deleted docs are removed from docMap and Trie
        assertNull(store.get(doc1));
        assertNull(store.get(doc4));
    }

    @Test
    void testDeleteAllWithPrefixAndMetadata_NoMatches() throws IOException {
        // Delete all with prefix "xyz" (which doesn't exist)
        Set<URI> deletedDocs = store.deleteAllWithPrefixAndMetadata("xyz", Map.of("category", "fruit"));
        assertTrue(deletedDocs.isEmpty());

        // Delete all with prefix "apple" but with non-matching metadata
        Set<URI> deletedDocs2 = store.deleteAllWithPrefixAndMetadata("apple", Map.of("category", "meat"));
        assertTrue(deletedDocs2.isEmpty());

        // Ensure all documents still exist
        assertNotNull(store.get(doc1));
        assertNotNull(store.get(doc2));
        assertNotNull(store.get(doc3));
        assertNotNull(store.get(doc4));
    }

    @Test
    void testUndoDeleteAllWithPrefixAndMetadata() throws IOException {
        // Delete all documents matching prefix "app" and metadata category="fruit"
        store.deleteAllWithPrefixAndMetadata("app", Map.of("category", "fruit"));

        // Ensure doc1 and doc4 are deleted
        assertNull(store.get(doc1));
        assertNull(store.get(doc4));

        // Undo the deletion
        store.undo();

        // Ensure doc1 and doc4 are restored
        assertNotNull(store.get(doc1));
        assertNotNull(store.get(doc4));
    }
}
