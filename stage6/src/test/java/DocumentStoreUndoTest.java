import edu.yu.cs.com1320.project.stage6.*;
import edu.yu.cs.com1320.project.stage6.impl.*;
import org.junit.jupiter.api.*;

import java.io.*;
import java.net.URI;
import java.nio.file.Files;
import java.util.*;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;

@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
public class DocumentStoreUndoTest {

    private DocumentStore store;
    private File tempDir;
    private URI[] uris;

    @BeforeEach
    void setup() throws IOException {
        tempDir = Files.createTempDirectory("docstore_test").toFile();
        store = new DocumentStoreImpl(tempDir);
        uris = new URI[10];
        for (int i = 0; i < 10; i++) {
            uris[i] = URI.create("doc://" + i);
            store.put(txt("doc" + i), uris[i], DocumentStore.DocumentFormat.TXT);
        }
        store.setMaxDocumentCount(5);
    }

    @AfterEach
    void cleanup() {
        for (URI uri : uris) {
            File f = jsonPath(tempDir, uri);
            if (f.exists()) f.delete();
        }
    }

    private InputStream txt(String s) {
        return new ByteArrayInputStream(s.getBytes());
    }

    private static File jsonPath(File baseDir, URI uri) {
        String host = uri.getHost();
        String path = uri.getPath().startsWith("/") ? uri.getPath().substring(1) : uri.getPath();
        File f = new File(baseDir, host);
        String[] parts = path.split("/");
        for (int i = 0; i < parts.length - 1; i++) f = new File(f, parts[i]);
        return new File(f, parts[parts.length - 1] + ".json");
    }

    private Set<URI> urisInMemory() {
        Set<URI> inMemory = new HashSet<>();
        for (int i = 0; i < 10; i++) {
            if (!jsonPath(tempDir, uris[i]).exists()) {
                inMemory.add(uris[i]);
            }
        }
        return inMemory;
    }

    private Set<URI> urisOnDisk() {
        return Arrays.stream(uris)
                .filter(uri -> jsonPath(tempDir, uri).exists())
                .collect(Collectors.toSet());
    }

    @Test
    void undoPutEviction() throws Exception {
        URI newUri = URI.create("doc://new");
        store.put(txt("new"), newUri, DocumentStore.DocumentFormat.TXT); // triggers eviction
        assertTrue(jsonPath(tempDir, uris[5]).exists()); // LRU was pushed
        assertFalse(jsonPath(tempDir, newUri).exists()); // new doc in memory

        store.undo(); // undo the put
        assertNull(store.get(newUri));
        assertFalse(jsonPath(tempDir, newUri).exists());
    }

    @Test
    void undoDeleteRestoresDocToRAMAndEvictsAnother() throws Exception {
        store.delete(uris[2]);
        assertNull(store.get(uris[2]));
        store.undo(); // restores doc2

        assertEquals("doc2", store.get(uris[2]).getDocumentTxt());
        assertTrue(urisInMemory().contains(uris[2]));
        assertEquals(5, urisInMemory().size());
        assertEquals(5, urisOnDisk().size());
    }

    @Test
    void undoReplacePutRestoresOldVersionAndEvictsLRU() throws Exception {
        store.put(txt("doc1-new"), uris[1], DocumentStore.DocumentFormat.TXT);
        assertEquals("doc1-new", store.get(uris[1]).getDocumentTxt());
        store.undo();

        assertEquals("doc1", store.get(uris[1]).getDocumentTxt());
        assertTrue(urisInMemory().contains(uris[1]));
        assertEquals(5, urisInMemory().size());
        assertEquals(5, urisOnDisk().size());
    }

    @Test
    void undoByURIWorks() throws Exception {
        store.delete(uris[4]);
        store.undo(uris[4]);

        assertEquals("doc4", store.get(uris[4]).getDocumentTxt());
        assertTrue(urisInMemory().contains(uris[4]));
    }

    @Test
    void undoDeleteAllRestoresMultipleDocsAndEvictsOthers() throws Exception {
        store.setMetadata(uris[0], "tag", "common");
        store.setMetadata(uris[1], "tag", "common");
        store.setMetadata(uris[9], "tag", "other");
        HashMap<String, String> test = new HashMap<>();
        test.put("tag", "common");

        store.deleteAllWithMetadata(test);

        assertNull(store.get(uris[0]));
        assertNull(store.get(uris[1]));
        store.undo();

        assertEquals("doc0", store.get(uris[0]).getDocumentTxt());
        assertEquals("doc1", store.get(uris[1]).getDocumentTxt());
        Set<URI> mem = urisInMemory();
        assertTrue(mem.contains(uris[0]) || mem.contains(uris[1]));
        assertEquals(5, urisInMemory().size());
        assertEquals(5, urisOnDisk().size());
    }

    @Test
    void undoDeleteAllWithPrefixRestoresCorrectDocs() throws Exception {
        store.setMetadata(uris[2], "tag", "alpha");
        store.setMetadata(uris[3], "tag", "alpha");

        store.deleteAllWithPrefix("doc");
        assertNull(store.get(uris[2]));
        assertNull(store.get(uris[3]));

        store.undo();

        assertEquals("doc2", store.get(uris[2]).getDocumentTxt());
        assertEquals("doc3", store.get(uris[3]).getDocumentTxt());
        assertEquals(5, urisInMemory().size());
        assertEquals(5, urisOnDisk().size());
    }

    @Test
    void undoDeleteAllWithKeywordAndMetadataRestoresCorrectDocs() throws Exception {
        store.setMetadata(uris[5], "color", "red");
        store.setMetadata(uris[6], "color", "red");
        store.setMetadata(uris[7], "color", "blue");
        HashMap<String, String> test = new HashMap<>();
        test.put("color", "red");
        store.deleteAllWithKeywordAndMetadata("doc5", test);

        assertNull(store.get(uris[5]));
        store.undo();

        assertEquals("doc5", store.get(uris[5]).getDocumentTxt());
        assertEquals(5, urisInMemory().size());
        assertEquals(5, urisOnDisk().size());
    }

    @Test
    void undoDeleteAllWithPrefixAndMetadataRestoresCorrectDocs() throws Exception {
        store.setMetadata(uris[7], "x", "y");
        store.setMetadata(uris[8], "x", "y");
        HashMap<String, String> test = new HashMap<>();
        test.put("x", "y");
        store.deleteAllWithPrefixAndMetadata("doc", test);

        assertNull(store.get(uris[7]));
        assertNull(store.get(uris[8]));

        store.undo();

        assertEquals("doc7", store.get(uris[7]).getDocumentTxt());
        assertEquals("doc8", store.get(uris[8]).getDocumentTxt());
        assertEquals(5, urisInMemory().size());
        assertEquals(5, urisOnDisk().size());
    }

    @Test
    void multipleUndosBringBackDocsAndEvictOthers() throws Exception {
        store.delete(uris[0]);
        store.delete(uris[1]);
        store.delete(uris[2]);

        store.undo();
        store.undo();
        store.undo();

        assertEquals("doc0", store.get(uris[0]).getDocumentTxt());
        assertEquals("doc1", store.get(uris[1]).getDocumentTxt());
        assertEquals("doc2", store.get(uris[2]).getDocumentTxt());

        Set<URI> mem = urisInMemory();
        assertTrue(mem.contains(uris[0]));
        assertTrue(mem.contains(uris[1]));
        assertTrue(mem.contains(uris[2]));
        assertEquals(5, urisInMemory().size());
        assertEquals(5, urisOnDisk().size());
    }
}
