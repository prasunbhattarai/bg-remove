package com.udaan.image;

import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.ByteArrayOutputStream;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Properties;
import java.util.concurrent.Executors;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

class ImageUploadHandlerTest {

    @TempDir
    static Path storage;
    private static HttpServer server;
    private static ImageProcessingService service;
    private static String base;
    private final HttpClient client = HttpClient.newHttpClient();

    @BeforeAll
    static void start() throws Exception {
        assumeTrue(TestSupport.hasModel(SegmentationModel.ISNET_GENERAL.fileName), "ISNet model not downloaded");
        Properties p = new Properties();
        p.setProperty("pipeline.modelsDir", TestSupport.modelsDir().toString());
        p.setProperty("pipeline.maxUploadBytes", "2000000");
        service = new ImageProcessingService(PipelineConfig.load(p));
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/api/images", new ImageUploadHandler(service, storage));
        server.setExecutor(Executors.newFixedThreadPool(2));
        server.start();
        base = "http://127.0.0.1:" + server.getAddress().getPort() + "/api/images";
    }

    @AfterAll
    static void stop() {
        if (server != null) server.stop(0);
        if (service != null) service.close();
    }

    @Test
    void rawUploadReturnsPngAndStoresOriginalSeparately() throws Exception {
        byte[] upload = TestSupport.sampleBytes("lowres_headphones.jpg");
        HttpResponse<byte[]> res = client.send(HttpRequest.newBuilder(URI.create(base))
                .header("Content-Type", "image/jpeg")
                .POST(HttpRequest.BodyPublishers.ofByteArray(upload)).build(), HttpResponse.BodyHandlers.ofByteArray());

        assertEquals(200, res.statusCode(), new String(res.body(), StandardCharsets.UTF_8));
        assertEquals("image/png", res.headers().firstValue("Content-Type").orElseThrow());
        assertEquals("466x526", res.headers().firstValue("X-Image-Size").orElseThrow());
        String id = res.headers().firstValue("X-Image-Id").orElseThrow();

        Path original = storage.resolve("originals").resolve(id + ".jpg");
        Path processed = storage.resolve("processed").resolve(id + ".png");
        assertArrayEquals(upload, Files.readAllBytes(original), "original must be stored byte-for-byte");
        assertArrayEquals(res.body(), Files.readAllBytes(processed));

        HttpResponse<byte[]> orig = client.send(HttpRequest.newBuilder(URI.create(base + "/" + id + "/original")).build(),
                HttpResponse.BodyHandlers.ofByteArray());
        assertArrayEquals(upload, orig.body());
        HttpResponse<byte[]> proc = client.send(HttpRequest.newBuilder(URI.create(base + "/" + id)).build(),
                HttpResponse.BodyHandlers.ofByteArray());
        assertArrayEquals(res.body(), proc.body());
    }

    @Test
    void multipartUploadIsAccepted() throws Exception {
        byte[] upload = TestSupport.sampleBytes("lowres_headphones.jpg");
        String boundary = "----test" + System.nanoTime();
        ByteArrayOutputStream body = new ByteArrayOutputStream();
        body.write(("--" + boundary + "\r\nContent-Disposition: form-data; name=\"note\"\r\n\r\nhello\r\n").getBytes());
        body.write(("--" + boundary + "\r\nContent-Disposition: form-data; name=\"file\"; filename=\"h.jpg\"\r\n"
                + "Content-Type: image/jpeg\r\n\r\n").getBytes());
        body.write(upload);
        body.write(("\r\n--" + boundary + "--\r\n").getBytes());
        HttpResponse<byte[]> res = client.send(HttpRequest.newBuilder(URI.create(base))
                .header("Content-Type", "multipart/form-data; boundary=" + boundary)
                .POST(HttpRequest.BodyPublishers.ofByteArray(body.toByteArray())).build(), HttpResponse.BodyHandlers.ofByteArray());
        assertEquals(200, res.statusCode(), new String(res.body(), StandardCharsets.UTF_8));
        String id = res.headers().firstValue("X-Image-Id").orElseThrow();
        assertArrayEquals(upload, Files.readAllBytes(storage.resolve("originals").resolve(id + ".jpg")));
    }

    @Test
    void upscaleOptionsFromQueryString() throws Exception {
        byte[] upload = TestSupport.sampleBytes("lowres_headphones.jpg");
        HttpResponse<byte[]> res = client.send(HttpRequest.newBuilder(URI.create(base + "?upscale=bicubic&factor=4"))
                .POST(HttpRequest.BodyPublishers.ofByteArray(upload)).build(), HttpResponse.BodyHandlers.ofByteArray());
        assertEquals(200, res.statusCode());
        assertEquals("932x1052", res.headers().firstValue("X-Image-Size").orElseThrow());

        HttpResponse<String> bad = client.send(HttpRequest.newBuilder(URI.create(base + "?factor=3"))
                .POST(HttpRequest.BodyPublishers.ofByteArray(upload)).build(), HttpResponse.BodyHandlers.ofString());
        assertEquals(400, bad.statusCode());
        assertTrue(bad.body().contains("INVALID_REQUEST"));
    }

    @Test
    void errorsAreReturnedAsJson() throws Exception {
        HttpResponse<String> bad = post("this is not an image".getBytes());
        assertEquals(400, bad.statusCode());
        assertTrue(bad.body().contains("\"error\":\"INVALID_IMAGE\""), bad.body());

        byte[] jpeg = TestSupport.sampleBytes("plain_perfume_bottle.jpg");
        HttpResponse<String> corrupt = post(Arrays.copyOf(jpeg, jpeg.length / 2));
        assertEquals(400, corrupt.statusCode());
        assertTrue(corrupt.body().contains("CORRUPTED_IMAGE"), corrupt.body());

        HttpResponse<String> tooBig = post(new byte[2_200_000]);
        assertEquals(413, tooBig.statusCode());

        HttpResponse<String> missing = client.send(HttpRequest.newBuilder(URI.create(base + "/00000000-0000-0000-0000-000000000000")).build(),
                HttpResponse.BodyHandlers.ofString());
        assertEquals(404, missing.statusCode());
    }

    private HttpResponse<String> post(byte[] data) throws Exception {
        return client.send(HttpRequest.newBuilder(URI.create(base)).POST(HttpRequest.BodyPublishers.ofByteArray(data)).build(),
                HttpResponse.BodyHandlers.ofString());
    }
}
