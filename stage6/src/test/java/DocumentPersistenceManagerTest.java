
import edu.yu.cs.com1320.project.stage6.Document;
import edu.yu.cs.com1320.project.stage6.impl.DocumentImpl;
import edu.yu.cs.com1320.project.stage6.impl.DocumentPersistenceManager;
import org.junit.jupiter.api.*;
import java.io.File;
import java.net.URI;
import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class DocumentPersistenceManagerTest {

    private DocumentPersistenceManager pm;
    private File baseDir;

    @BeforeEach
    void setUp() {
        // Use a temporary directory for clean test isolation
        baseDir = new File(System.getProperty("java.io.tmpdir"), "docTest" + System.nanoTime());
        baseDir.mkdirs();
        pm = new DocumentPersistenceManager(baseDir);
    }

    @AfterEach
    void cleanUp() {
        deleteDirectory(baseDir);
    }

    private void deleteDirectory(File dir) {
        if (dir.isDirectory()) {
            for (File f : dir.listFiles()) {
                deleteDirectory(f);
            }
        }
        dir.delete();
    }

    @Test
    void testSerializeDeserializeTextDocument() throws Exception {
        URI uri = new URI("http://test.com/doc1");
        String text = "Hello world, hello again!";

        DocumentImpl doc = new DocumentImpl(uri, text, null);
        doc.setMetadataValue("author", "test");

        pm.serialize(uri, doc);
        System.out.println(uri);
        Document deserialized = pm.deserialize(uri);

        assertEquals(doc.getDocumentTxt(), deserialized.getDocumentTxt());
        assertEquals(doc.getKey(), deserialized.getKey());
        assertEquals(doc.getMetadata(), deserialized.getMetadata());
        assertEquals(doc.getWordMap(), deserialized.getWordMap());
    }

    @Test
    void testSerializeDeserializeBinaryDocument() throws Exception {
        URI uri = new URI("http://test.com/doc2");
        byte[] binary = {1, 2, 3, 4, 5};
        DocumentImpl doc = new DocumentImpl(uri, binary);
        doc.setMetadataValue("format", "image/png");

        pm.serialize(uri, doc);
        Document deserialized = pm.deserialize(uri);

        assertArrayEquals(binary, deserialized.getDocumentBinaryData());
        assertEquals(doc.getKey(), deserialized.getKey());
        assertEquals(doc.getMetadata(), deserialized.getMetadata());
    }

    @Test
    void testDelete() throws Exception {
        URI uri = new URI("http://test.com/doc3");
        String text = "Delete me!";
        DocumentImpl doc = new DocumentImpl(uri, text, null);

        pm.serialize(uri, doc);
        File docFile = uriToFile(uri);
        assertTrue(docFile.exists() || docFile.getParentFile().exists());
        assertTrue(pm.delete(uri));
    }

    private File uriToFile(URI uri) {
        // Step 1: Remove the scheme, get the host and path
        String host = uri.getHost(); // e.g. www.yu.edu
        String path = uri.getPath(); // e.g. /documents/doc1

        // Step 2: Remove leading slash from path if present
        if (path.startsWith("/")) {
            path = path.substring(1); // documents/doc1
        }

        // Step 3: Create a File object representing the base directory
        File file = (this.baseDir == null) ? new File(System.getProperty("user.dir")) : this.baseDir;

        // Step 4: Append the host (first directory)
        file = new File(file, host);

        // Step 5: Split the path into segments and build the directories
        String[] parts = path.split("/");
        for (int i = 0; i < parts.length - 1; i++) {
            file = new File(file, parts[i]);
        }

        // Step 6: Append the last segment as filename with ".json"
        String filename = parts[parts.length - 1] + ".json";
        file = new File(file, filename);

        return file;
    }
}
