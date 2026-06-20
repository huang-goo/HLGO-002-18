package com.apptasticsoftware.rssreader.module.mediarss;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.BufferedReader;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.*;

class MediaRssThumbnailDownloaderTest {

    private Path tempDir;
    private SimpleHttpServer simpleServer;
    private int serverPort;

    @BeforeEach
    void setUp() throws IOException {
        tempDir = Files.createTempDirectory("thumbnail-downloader-test");
    }

    @AfterEach
    void tearDown() throws IOException, InterruptedException {
        if (simpleServer != null) {
            simpleServer.stop();
        }
        if (tempDir != null && Files.exists(tempDir)) {
            Files.walk(tempDir)
                    .sorted((a, b) -> b.compareTo(a))
                    .forEach(path -> {
                        try {
                            Files.delete(path);
                        } catch (IOException ignored) {
                        }
                    });
        }
    }

    @Test
    void downloadResult_success() {
        DownloadResult result = new DownloadResult("http://example.com/image.jpg", true);
        result.setSavedFilePath("/tmp/image.jpg");
        result.setItemTitle("Test Title");
        result.setItemGuid("test-guid-123");

        assertTrue(result.isSuccess());
        assertThat(result.getThumbnailUrl()).isEqualTo("http://example.com/image.jpg");
        assertThat(result.getSavedFilePath()).hasValue("/tmp/image.jpg");
        assertThat(result.getErrorMessage()).isEmpty();
        assertThat(result.getItemTitle()).hasValue("Test Title");
        assertThat(result.getItemGuid()).hasValue("test-guid-123");
    }

    @Test
    void downloadResult_failure() {
        DownloadResult result = new DownloadResult("http://example.com/image.jpg", false);
        result.setErrorMessage("Connection timeout");

        assertFalse(result.isSuccess());
        assertThat(result.getErrorMessage()).hasValue("Connection timeout");
        assertThat(result.getSavedFilePath()).isEmpty();
    }

    @Test
    void downloadResult_toString_success() {
        DownloadResult result = new DownloadResult("http://example.com/image.jpg", true);
        result.setSavedFilePath("/tmp/image.jpg");

        String str = result.toString();
        assertThat(str).contains("SUCCESS");
        assertThat(str).contains("http://example.com/image.jpg");
        assertThat(str).contains("/tmp/image.jpg");
    }

    @Test
    void downloadResult_toString_failure() {
        DownloadResult result = new DownloadResult("http://example.com/image.jpg", false);
        result.setErrorMessage("Not found");

        String str = result.toString();
        assertThat(str).contains("FAILED");
        assertThat(str).contains("http://example.com/image.jpg");
        assertThat(str).contains("Not found");
    }

    @Test
    void downloadSummary_calculation() {
        List<DownloadResult> results = List.of(
                new DownloadResult("url1", true),
                new DownloadResult("url2", true),
                new DownloadResult("url3", false),
                new DownloadResult("url4", false),
                new DownloadResult("url5", false)
        );

        MediaRssThumbnailDownloader.DownloadSummary summary = MediaRssThumbnailDownloader.getSummary(results);

        assertThat(summary.getTotal()).isEqualTo(5);
        assertThat(summary.getSuccessCount()).isEqualTo(2);
        assertThat(summary.getFailureCount()).isEqualTo(3);
    }

    @Test
    void downloadSummary_toString() {
        List<DownloadResult> results = List.of(
                new DownloadResult("url1", true),
                new DownloadResult("url2", false)
        );

        MediaRssThumbnailDownloader.DownloadSummary summary = MediaRssThumbnailDownloader.getSummary(results);
        String str = summary.toString();

        assertThat(str).contains("Total: 2");
        assertThat(str).contains("Success: 1");
        assertThat(str).contains("Failed: 1");
    }

    @Test
    void downloadSummary_emptyList() {
        List<DownloadResult> results = List.of();

        MediaRssThumbnailDownloader.DownloadSummary summary = MediaRssThumbnailDownloader.getSummary(results);

        assertThat(summary.getTotal()).isZero();
        assertThat(summary.getSuccessCount()).isZero();
        assertThat(summary.getFailureCount()).isZero();
    }

    @Test
    void download_fromInputStream_withMockServer() throws Exception {
        startSimpleServer();

        String rssXml = createTestRssFeed();
        InputStream inputStream = new ByteArrayInputStream(rssXml.getBytes());

        MediaRssThumbnailDownloader downloader = new MediaRssThumbnailDownloader();
        List<DownloadResult> results = downloader.download(inputStream, tempDir.toString());

        assertThat(results).isNotEmpty();

        long successCount = results.stream().filter(DownloadResult::isSuccess).count();
        assertThat(successCount).isGreaterThan(0);

        long fileCount = Files.list(tempDir).count();
        assertThat(fileCount).isGreaterThan(0);
    }

    @Test
    void download_createsOutputDirectory() throws Exception {
        Path newDir = tempDir.resolve("subdir").resolve("images");
        assertThat(Files.exists(newDir)).isFalse();

        startSimpleServer();
        String rssXml = createTestRssFeed();
        InputStream inputStream = new ByteArrayInputStream(rssXml.getBytes());

        MediaRssThumbnailDownloader downloader = new MediaRssThumbnailDownloader();
        downloader.download(inputStream, newDir.toString());

        assertThat(Files.exists(newDir)).isTrue();
        assertThat(Files.isDirectory(newDir)).isTrue();
    }

    @Test
    void download_emptyFeed_returnsEmptyResults() throws IOException {
        String rssXml = "<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n" +
                "<rss version=\"2.0\">\n" +
                "  <channel>\n" +
                "    <title>Test Channel</title>\n" +
                "    <link>http://example.com</link>\n" +
                "    <description>Test Description</description>\n" +
                "  </channel>\n" +
                "</rss>";

        InputStream inputStream = new ByteArrayInputStream(rssXml.getBytes());
        MediaRssThumbnailDownloader downloader = new MediaRssThumbnailDownloader();
        List<DownloadResult> results = downloader.download(inputStream, tempDir.toString());

        assertThat(results).isEmpty();
    }

    @Test
    void downloadResult_equalsAndHashCode() {
        DownloadResult result1 = new DownloadResult("http://example.com/image.jpg", true);
        result1.setSavedFilePath("/tmp/image.jpg");
        result1.setItemTitle("Title");

        DownloadResult result2 = new DownloadResult("http://example.com/image.jpg", true);
        result2.setSavedFilePath("/tmp/image.jpg");
        result2.setItemTitle("Title");

        DownloadResult result3 = new DownloadResult("http://example.com/other.jpg", true);

        assertThat(result1).isEqualTo(result2);
        assertThat(result1.hashCode()).isEqualTo(result2.hashCode());
        assertThat(result1).isNotEqualTo(result3);
    }

    @Test
    void downloadSummary_equalsAndHashCode() {
        MediaRssThumbnailDownloader.DownloadSummary summary1 = new MediaRssThumbnailDownloader.DownloadSummary(10, 8, 2);
        MediaRssThumbnailDownloader.DownloadSummary summary2 = new MediaRssThumbnailDownloader.DownloadSummary(10, 8, 2);
        MediaRssThumbnailDownloader.DownloadSummary summary3 = new MediaRssThumbnailDownloader.DownloadSummary(10, 7, 3);

        assertThat(summary1).isEqualTo(summary2);
        assertThat(summary1.hashCode()).isEqualTo(summary2.hashCode());
        assertThat(summary1).isNotEqualTo(summary3);
    }

    @Test
    void setIncludeFlags() {
        MediaRssThumbnailDownloader downloader = new MediaRssThumbnailDownloader();

        assertTrue(downloader.isIncludeItemThumbnails());
        assertTrue(downloader.isIncludeContentThumbnails());
        assertTrue(downloader.isIncludeGroupThumbnails());

        downloader.setIncludeItemThumbnails(false);
        downloader.setIncludeContentThumbnails(false);
        downloader.setIncludeGroupThumbnails(false);

        assertFalse(downloader.isIncludeItemThumbnails());
        assertFalse(downloader.isIncludeContentThumbnails());
        assertFalse(downloader.isIncludeGroupThumbnails());
    }

    @Test
    void download_withInvalidUrls_returnsFailureResults() throws IOException {
        String rssXml = "<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n" +
                "<rss version=\"2.0\" xmlns:media=\"http://search.yahoo.com/mrss/\">\n" +
                "  <channel>\n" +
                "    <title>Test Channel</title>\n" +
                "    <link>http://example.com</link>\n" +
                "    <description>Test Description</description>\n" +
                "    <item>\n" +
                "      <title>Test Item</title>\n" +
                "      <link>http://example.com/item1</link>\n" +
                "      <media:thumbnail url=\"http://invalid-host-that-does-not-exist.example.com/image.jpg\"/>\n" +
                "    </item>\n" +
                "  </channel>\n" +
                "</rss>";

        InputStream inputStream = new ByteArrayInputStream(rssXml.getBytes());
        MediaRssThumbnailDownloader downloader = new MediaRssThumbnailDownloader();
        List<DownloadResult> results = downloader.download(inputStream, tempDir.toString());

        assertThat(results).hasSize(1);
        assertFalse(results.get(0).isSuccess());
        assertThat(results.get(0).getErrorMessage()).isPresent();
    }

    private void startSimpleServer() throws IOException, InterruptedException {
        simpleServer = new SimpleHttpServer();
        simpleServer.start();
        serverPort = simpleServer.getPort();
    }

    private String createTestRssFeed() {
        String imageUrl = "http://localhost:" + serverPort + "/test-image.jpg";

        return "<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n" +
                "<rss version=\"2.0\" xmlns:media=\"http://search.yahoo.com/mrss/\">\n" +
                "  <channel>\n" +
                "    <title>Test Channel</title>\n" +
                "    <link>http://example.com</link>\n" +
                "    <description>Test Description</description>\n" +
                "    <item>\n" +
                "      <title>Test Item 1</title>\n" +
                "      <link>http://example.com/item1</link>\n" +
                "      <guid>test-guid-1</guid>\n" +
                "      <media:thumbnail url=\"" + imageUrl + "\" width=\"100\" height=\"100\"/>\n" +
                "    </item>\n" +
                "    <item>\n" +
                "      <title>Test Item 2</title>\n" +
                "      <link>http://example.com/item2</link>\n" +
                "      <guid>test-guid-2</guid>\n" +
                "      <media:content url=\"http://example.com/video.mp4\">\n" +
                "        <media:thumbnail url=\"" + imageUrl + "\" width=\"200\" height=\"200\"/>\n" +
                "      </media:content>\n" +
                "    </item>\n" +
                "  </channel>\n" +
                "</rss>";
    }

    private static class SimpleHttpServer {
        private final ServerSocket serverSocket;
        private Thread serverThread;
        private volatile boolean running = true;
        private final CountDownLatch startedLatch = new CountDownLatch(1);

        public SimpleHttpServer() throws IOException {
            serverSocket = new ServerSocket(0);
        }

        public int getPort() {
            return serverSocket.getLocalPort();
        }

        public void start() throws InterruptedException {
            serverThread = new Thread(() -> {
                startedLatch.countDown();
                while (running) {
                    try {
                        Socket clientSocket = serverSocket.accept();
                        handleRequest(clientSocket);
                    } catch (IOException e) {
                        if (running) {
                            e.printStackTrace();
                        }
                    }
                }
            });
            serverThread.setDaemon(true);
            serverThread.start();
            startedLatch.await(5, TimeUnit.SECONDS);
        }

        private void handleRequest(Socket clientSocket) throws IOException {
            try (
                    BufferedReader in = new BufferedReader(new InputStreamReader(clientSocket.getInputStream()));
                    OutputStream out = clientSocket.getOutputStream()
            ) {
                String requestLine = in.readLine();
                if (requestLine == null) {
                    return;
                }

                while (in.ready()) {
                    in.readLine();
                }

                byte[] imageBytes = new byte[256];
                for (int i = 0; i < imageBytes.length; i++) {
                    imageBytes[i] = (byte) (i % 256);
                }

                String response = "HTTP/1.1 200 OK\r\n" +
                        "Content-Type: image/jpeg\r\n" +
                        "Content-Length: " + imageBytes.length + "\r\n" +
                        "Connection: close\r\n" +
                        "\r\n";

                out.write(response.getBytes());
                out.write(imageBytes);
                out.flush();
            }
        }

        public void stop() throws IOException, InterruptedException {
            running = false;
            serverSocket.close();
            if (serverThread != null) {
                serverThread.join(1000);
            }
        }
    }
}
