package edu.yu.cs.com1320.project.stage6.impl;
import com.google.gson.*;
import com.google.gson.reflect.TypeToken;
import edu.yu.cs.com1320.project.stage6.Document;
import edu.yu.cs.com1320.project.stage6.PersistenceManager;
import jakarta.xml.bind.DatatypeConverter;

import java.io.*;
import java.lang.reflect.Type;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;

public class DocumentPersistenceManager implements PersistenceManager<URI, Document> {
        private final File baseDir;
        private final Gson gson;

    private class DocumentSerializer implements JsonSerializer<Document> {
        public JsonElement serialize(Document src, Type typeOfSrc, JsonSerializationContext context) {
            JsonObject obj = new JsonObject();
            obj.addProperty("uri", src.getKey().toString());
            if (src.getDocumentTxt() != null) {
                obj.addProperty("text", src.getDocumentTxt());
            } else {
                obj.addProperty("binary", DatatypeConverter.printBase64Binary(src.getDocumentBinaryData()));
            }
            obj.add("wordMap", new Gson().toJsonTree(src.getWordMap()));
            obj.add("metadata", new Gson().toJsonTree(src.getMetadata()));
            return obj;
        }
    }

    private class DocumentDeserializer implements JsonDeserializer<Document> {
        public Document deserialize(JsonElement json, Type typeOfT, JsonDeserializationContext context) throws JsonParseException {
            JsonObject obj = json.getAsJsonObject();
            URI uri = URI.create(obj.get("uri").getAsString());
            Map<String,String> metatemp = new Gson().fromJson(obj.get("metadata"), new TypeToken<Map<String,String>>(){}.getType());
            HashMap<String,String> metadata = new HashMap<>(metatemp);
            Map<String,Integer> wordMap = new Gson().fromJson(obj.get("wordMap"), new TypeToken<Map<String,Integer>>(){}.getType());
            Document doc;
            if (obj.has("text")) {
                String text = obj.get("text").getAsString();
                doc = new DocumentImpl(uri, text, wordMap);
            } else {
                byte[] binary = DatatypeConverter.parseBase64Binary(obj.get("binary").getAsString());
                doc = new DocumentImpl(uri, binary);
                //doc.setWordMap(wordMap); // Even binary docs need to store this
            }
            doc.setMetadata(metadata);
            return doc;
        }
    }


        public DocumentPersistenceManager(File baseDir) {
            this.baseDir = (baseDir == null ? new File(System.getProperty("user.dir")) : baseDir);
            this.gson = new GsonBuilder()
                    .registerTypeAdapter(Document.class, new DocumentSerializer())
                    .registerTypeAdapter(Document.class, new DocumentDeserializer())
                    .create();
        }

        public void serialize(URI key, Document val) throws IOException {
            if (key == null || val == null) {
                throw new NullPointerException("key and val must be non‑null");
            }
            File file = uriToFile(key);
            if (!file.getParentFile().exists() && !file.getParentFile().mkdirs()) {
                throw new IOException("Failed to create directory structure for " + file.getAbsolutePath());
            }
            try (Writer writer = new OutputStreamWriter(new FileOutputStream(file), StandardCharsets.UTF_8)) {
                gson.toJson(val, Document.class, writer);
            }
        }

        public Document deserialize(URI key) throws IOException {
            if (key == null) {
                throw new NullPointerException("key cannot be null");
            }
            File file = uriToFile(key);
            if (!file.exists()) {
               throw new FileNotFoundException("no file to deserialize");
            }
            try (Reader reader = new FileReader(file)) {
                Document document = gson.fromJson(reader, Document.class);
                if (document == null) {
                    throw new IOException("Deserialized document is null for URI: " + key);
                }
                this.delete(key);
                return document;
            } catch (JsonSyntaxException | JsonIOException | ClassCastException e) {
                throw new IOException("Failed to deserialize document at " + file.getAbsolutePath(), e);
            }
        }

    public boolean delete(URI uri) throws IOException {
        if (uri == null) {
            throw new IllegalArgumentException("URI cannot be null");
        }
        File file = uriToFile(uri);
        if (!file.exists()) {
            return false;
        }
        return file.delete();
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