package com.apptasticsoftware.rssreader.module.mediarss;

import java.util.Objects;
import java.util.Optional;

public class DownloadResult {
    private final String thumbnailUrl;
    private final boolean success;
    private String savedFilePath;
    private String errorMessage;
    private String itemTitle;
    private String itemGuid;

    public DownloadResult(String thumbnailUrl, boolean success) {
        this.thumbnailUrl = thumbnailUrl;
        this.success = success;
    }

    public String getThumbnailUrl() {
        return thumbnailUrl;
    }

    public boolean isSuccess() {
        return success;
    }

    public Optional<String> getSavedFilePath() {
        return Optional.ofNullable(savedFilePath);
    }

    public void setSavedFilePath(String savedFilePath) {
        this.savedFilePath = savedFilePath;
    }

    public Optional<String> getErrorMessage() {
        return Optional.ofNullable(errorMessage);
    }

    public void setErrorMessage(String errorMessage) {
        this.errorMessage = errorMessage;
    }

    public Optional<String> getItemTitle() {
        return Optional.ofNullable(itemTitle);
    }

    public void setItemTitle(String itemTitle) {
        this.itemTitle = itemTitle;
    }

    public Optional<String> getItemGuid() {
        return Optional.ofNullable(itemGuid);
    }

    public void setItemGuid(String itemGuid) {
        this.itemGuid = itemGuid;
    }

    @Override
    public boolean equals(Object o) {
        if (o == null || getClass() != o.getClass()) return false;
        DownloadResult that = (DownloadResult) o;
        return success == that.success && Objects.equals(thumbnailUrl, that.thumbnailUrl) && Objects.equals(savedFilePath, that.savedFilePath) && Objects.equals(errorMessage, that.errorMessage) && Objects.equals(itemTitle, that.itemTitle) && Objects.equals(itemGuid, that.itemGuid);
    }

    @Override
    public int hashCode() {
        return Objects.hash(thumbnailUrl, success, savedFilePath, errorMessage, itemTitle, itemGuid);
    }

    @Override
    public String toString() {
        if (success) {
            return "SUCCESS - " + thumbnailUrl + " -> " + savedFilePath;
        } else {
            return "FAILED - " + thumbnailUrl + " - " + errorMessage;
        }
    }
}
