package com.apptasticsoftware.rssreader.module.mediarss;

import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

public class MediaRssThumbnailDownloader {
    private final MediaRssFeedReader feedReader;
    private final HttpClient httpClient;
    private boolean includeContentThumbnails = true;
    private boolean includeGroupThumbnails = true;
    private boolean includeItemThumbnails = true;

    public MediaRssThumbnailDownloader() {
        this.feedReader = new MediaRssFeedReader();
        this.httpClient = HttpClient.newHttpClient();
    }

    public MediaRssThumbnailDownloader(HttpClient httpClient) {
        this.feedReader = new MediaRssFeedReader(httpClient);
        this.httpClient = httpClient;
    }

    public boolean isIncludeContentThumbnails() {
        return includeContentThumbnails;
    }

    public void setIncludeContentThumbnails(boolean includeContentThumbnails) {
        this.includeContentThumbnails = includeContentThumbnails;
    }

    public boolean isIncludeGroupThumbnails() {
        return includeGroupThumbnails;
    }

    public void setIncludeGroupThumbnails(boolean includeGroupThumbnails) {
        this.includeGroupThumbnails = includeGroupThumbnails;
    }

    public boolean isIncludeItemThumbnails() {
        return includeItemThumbnails;
    }

    public void setIncludeItemThumbnails(boolean includeItemThumbnails) {
        this.includeItemThumbnails = includeItemThumbnails;
    }

    public List<DownloadResult> download(String feedUrl, String outputDirectory) throws IOException {
        Path outputPath = Path.of(outputDirectory);
        ensureDirectory(outputPath);

        List<DownloadResult> results = new ArrayList<>();
        List<MediaRssItem> items = feedReader.read(feedUrl).toList();

        for (MediaRssItem item : items) {
            results.addAll(downloadItemThumbnails(item, outputPath));
        }

        return results;
    }

    public List<DownloadResult> download(InputStream inputStream, String outputDirectory) throws IOException {
        Path outputPath = Path.of(outputDirectory);
        ensureDirectory(outputPath);

        List<DownloadResult> results = new ArrayList<>();
        List<MediaRssItem> items = feedReader.read(inputStream).toList();

        for (MediaRssItem item : items) {
            results.addAll(downloadItemThumbnails(item, outputPath));
        }

        return results;
    }

    private List<DownloadResult> downloadItemThumbnails(MediaRssItem item, Path outputPath) {
        List<DownloadResult> results = new ArrayList<>();
        String itemTitle = item.getTitle().orElse(null);
        String itemGuid = item.getGuid().orElse(null);

        if (includeItemThumbnails) {
            for (MediaThumbnail thumbnail : item.getMediaThumbnails()) {
                DownloadResult result = downloadThumbnail(thumbnail.getUrl(), outputPath);
                result.setItemTitle(itemTitle);
                result.setItemGuid(itemGuid);
                results.add(result);
            }
        }

        if (includeContentThumbnails) {
            for (MediaContent content : item.getMediaContents()) {
                for (MediaThumbnail thumbnail : content.getMediaThumbnails()) {
                    DownloadResult result = downloadThumbnail(thumbnail.getUrl(), outputPath);
                    result.setItemTitle(itemTitle);
                    result.setItemGuid(itemGuid);
                    results.add(result);
                }
            }
        }

        if (includeGroupThumbnails) {
            item.getMediaGroup().ifPresent(group -> {
                for (MediaThumbnail thumbnail : group.getMediaThumbnails()) {
                    DownloadResult result = downloadThumbnail(thumbnail.getUrl(), outputPath);
                    result.setItemTitle(itemTitle);
                    result.setItemGuid(itemGuid);
                    results.add(result);
                }

                for (MediaContent content : group.getMediaContents()) {
                    for (MediaThumbnail thumbnail : content.getMediaThumbnails()) {
                        DownloadResult result = downloadThumbnail(thumbnail.getUrl(), outputPath);
                        result.setItemTitle(itemTitle);
                        result.setItemGuid(itemGuid);
                        results.add(result);
                    }
                }
            });
        }

        return results;
    }

    private DownloadResult downloadThumbnail(String url, Path outputPath) {
        DownloadResult result = new DownloadResult(url, false);

        if (url == null || url.isBlank()) {
            result.setErrorMessage("URL is empty or null");
            return result;
        }

        try {
            String fileName = extractFileName(url);
            Path filePath = resolveUniqueFilePath(outputPath, fileName);

            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create(url))
                    .GET()
                    .build();

            HttpResponse<InputStream> response = httpClient.send(
                    request,
                    HttpResponse.BodyHandlers.ofInputStream()
            );

            if (response.statusCode() >= 200 && response.statusCode() < 300) {
                try (InputStream is = response.body()) {
                    Files.copy(is, filePath, StandardCopyOption.REPLACE_EXISTING);
                }
                result = new DownloadResult(url, true);
                result.setSavedFilePath(filePath.toString());
            } else {
                result.setErrorMessage("HTTP status code: " + response.statusCode());
            }
        } catch (IOException | InterruptedException e) {
            String message = e.getMessage();
            if (message == null || message.isBlank()) {
                message = e.getClass().getSimpleName();
            }
            result.setErrorMessage(message);
            Thread.currentThread().interrupt();
        } catch (IllegalArgumentException e) {
            String message = e.getMessage();
            if (message == null || message.isBlank()) {
                message = e.getClass().getSimpleName();
            }
            result.setErrorMessage("Invalid URL: " + message);
        }

        return result;
    }

    private String extractFileName(String url) {
        String path = URI.create(url).getPath();
        path = path.substring(path.lastIndexOf('/') + 1);

        if (path.isEmpty()) {
            path = "thumbnail";
        }

        int queryIndex = path.indexOf('?');
        if (queryIndex > 0) {
            path = path.substring(0, queryIndex);
        }

        return sanitizeFileName(path);
    }

    private String sanitizeFileName(String fileName) {
        return fileName.replaceAll("[^a-zA-Z0-9._-]", "_");
    }

    private Path resolveUniqueFilePath(Path directory, String fileName) {
        Path filePath = directory.resolve(fileName);
        if (!Files.exists(filePath)) {
            return filePath;
        }

        String baseName;
        String extension = "";
        int dotIndex = fileName.lastIndexOf('.');
        if (dotIndex > 0) {
            baseName = fileName.substring(0, dotIndex);
            extension = fileName.substring(dotIndex);
        } else {
            baseName = fileName;
        }

        int counter = 1;
        while (Files.exists(directory.resolve(baseName + "_" + counter + extension))) {
            counter++;
        }

        return directory.resolve(baseName + "_" + counter + extension);
    }

    private void ensureDirectory(Path directory) throws IOException {
        if (!Files.exists(directory)) {
            Files.createDirectories(directory);
        }
        if (!Files.isDirectory(directory)) {
            throw new IOException("Output path is not a directory: " + directory);
        }
    }

    public static DownloadSummary getSummary(List<DownloadResult> results) {
        long successCount = results.stream().filter(DownloadResult::isSuccess).count();
        long failureCount = results.size() - successCount;
        return new DownloadSummary(results.size(), (int) successCount, (int) failureCount);
    }

    public static class DownloadSummary {
        private final int total;
        private final int successCount;
        private final int failureCount;

        public DownloadSummary(int total, int successCount, int failureCount) {
            this.total = total;
            this.successCount = successCount;
            this.failureCount = failureCount;
        }

        public int getTotal() {
            return total;
        }

        public int getSuccessCount() {
            return successCount;
        }

        public int getFailureCount() {
            return failureCount;
        }

        @Override
        public boolean equals(Object o) {
            if (o == null || getClass() != o.getClass()) return false;
            DownloadSummary that = (DownloadSummary) o;
            return total == that.total && successCount == that.successCount && failureCount == that.failureCount;
        }

        @Override
        public int hashCode() {
            return Objects.hash(total, successCount, failureCount);
        }

        @Override
        public String toString() {
            return "Total: " + total + ", Success: " + successCount + ", Failed: " + failureCount;
        }
    }
}
