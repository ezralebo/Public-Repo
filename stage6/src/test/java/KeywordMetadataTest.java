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

public class KeywordMetadataTest {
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
    void testSearchByKeywordAndMetadata() throws IOException {
        // Search for documents containing "apple" and metadata category="fruit"
        List<Document> results = store.searchByKeywordAndMetadata("apple", Map.of("category", "fruit"));

        // Ensure only doc1 matches (doc4 contains "applesauce", not "apple")
        assertEquals(1, results.size());
        assertEquals(doc1, results.get(0).getKey());

        // Ensure doc2 (wrong metadata) and doc3 (wrong text) are not included
        assertFalse(results.stream().anyMatch(doc -> doc.getKey().equals(doc2)));
        assertFalse(results.stream().anyMatch(doc -> doc.getKey().equals(doc3)));
        assertFalse(results.stream().anyMatch(doc -> doc.getKey().equals(doc4)));
    }

    @Test
    void testSearchByKeywordAndMetadata_NoMatches() throws IOException {
        // Search for documents with "xyz" (which doesn't exist)
        List<Document> results = store.searchByKeywordAndMetadata("xyz", Map.of("category", "fruit"));
        assertTrue(results.isEmpty());

        // Search for "apple" but with non-matching metadata
        List<Document> results2 = store.searchByKeywordAndMetadata("apple", Map.of("category", "meat"));
        assertTrue(results2.isEmpty());
    }

    @Test
    void testDeleteAllWithKeywordAndMetadata() throws IOException {
        // Delete all documents containing "apple" AND metadata category="fruit"
        Set<URI> deletedDocs = store.deleteAllWithKeywordAndMetadata("apple", Map.of("category", "fruit"));

        // Ensure only doc1 is deleted
        assertEquals(1, deletedDocs.size());
        assertTrue(deletedDocs.contains(doc1));

        // Ensure doc2 (wrong metadata) and doc3 (wrong text) remain
        assertNotNull(store.get(doc2));
        assertNotNull(store.get(doc3));
        assertNotNull(store.get(doc4)); // doc4 has different word ("applesauce")

        // Ensure deleted doc1 is removed from docMap and Trie
        assertNull(store.get(doc1));
    }

    @Test
    void testDeleteAllWithKeywordAndMetadata_NoMatches() throws IOException {
        // Delete all with keyword "xyz" (which doesn't exist)
        Set<URI> deletedDocs = store.deleteAllWithKeywordAndMetadata("xyz", Map.of("category", "fruit"));
        assertTrue(deletedDocs.isEmpty());

        // Delete all with keyword "apple" but with non-matching metadata
        Set<URI> deletedDocs2 = store.deleteAllWithKeywordAndMetadata("apple", Map.of("category", "meat"));
        assertTrue(deletedDocs2.isEmpty());

        // Ensure all documents still exist
        assertNotNull(store.get(doc1));
        assertNotNull(store.get(doc2));
        assertNotNull(store.get(doc3));
        assertNotNull(store.get(doc4));
    }

    @Test
    void testUndoDeleteAllWithKeywordAndMetadata() throws IOException {
        // Delete all documents matching keyword "apple" and metadata category="fruit"
        store.deleteAllWithKeywordAndMetadata("apple", Map.of("category", "fruit"));

        // Ensure doc1 is deleted
        assertNull(store.get(doc1));

        // Undo the deletion
        store.undo();

        // Ensure doc1 is restored
        assertNotNull(store.get(doc1));
    }
}