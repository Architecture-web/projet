package com.skillquest.community.domain;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;

/**
 * Fiche de révision, résumé ou lien partagé au sein d'un groupe d'étude.
 */
@Document(collection = "shared_resources")
public class SharedResource {

    @Id
    private String id;
    @Indexed
    private String groupId;
    private String authorId;
    private String authorName;
    private String title;
    private ResourceType resourceType = ResourceType.NOTE;
    private String contentOrUrl;
    private List<String> tags = new ArrayList<>();
    private int likesCount;
    private Instant createdAt = Instant.now();

    public SharedResource() {
    }

    public SharedResource(String groupId, String authorId, String authorName, String title,
                          ResourceType resourceType, String contentOrUrl, List<String> tags) {
        this.groupId = groupId;
        this.authorId = authorId;
        this.authorName = authorName;
        this.title = title;
        this.resourceType = resourceType == null ? ResourceType.NOTE : resourceType;
        this.contentOrUrl = contentOrUrl;
        this.tags = tags == null ? new ArrayList<>() : new ArrayList<>(tags);
        this.createdAt = Instant.now();
    }

    public int like() {
        this.likesCount++;
        return this.likesCount;
    }

    public String getId() { return id; }
    public void setId(String id) { this.id = id; }
    public String getGroupId() { return groupId; }
    public void setGroupId(String groupId) { this.groupId = groupId; }
    public String getAuthorId() { return authorId; }
    public void setAuthorId(String authorId) { this.authorId = authorId; }
    public String getAuthorName() { return authorName; }
    public void setAuthorName(String authorName) { this.authorName = authorName; }
    public String getTitle() { return title; }
    public void setTitle(String title) { this.title = title; }
    public ResourceType getResourceType() { return resourceType; }
    public void setResourceType(ResourceType resourceType) { this.resourceType = resourceType; }
    public String getContentOrUrl() { return contentOrUrl; }
    public void setContentOrUrl(String contentOrUrl) { this.contentOrUrl = contentOrUrl; }
    public List<String> getTags() { return tags; }
    public void setTags(List<String> tags) { this.tags = tags; }
    public int getLikesCount() { return likesCount; }
    public void setLikesCount(int likesCount) { this.likesCount = likesCount; }
    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }
}
