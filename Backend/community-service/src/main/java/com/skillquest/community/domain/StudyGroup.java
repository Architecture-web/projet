package com.skillquest.community.domain;

import java.time.Instant;
import java.util.LinkedHashSet;
import java.util.Set;

import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;

/**
 * Groupe d'étude collaboratif autour d'un cours, d'un webinaire ou d'un thème technique.
 */
@Document(collection = "study_groups")
public class StudyGroup {

    @Id
    private String id;
    private String name;
    private String description;
    @Indexed
    private String topicTag;
    private String courseId;
    private String eventId;
    private String creatorId;
    @Indexed
    private Set<String> memberIds = new LinkedHashSet<>();
    private Set<String> certifiedMentorIds = new LinkedHashSet<>();
    private boolean isPrivate;
    private Instant createdAt = Instant.now();

    public StudyGroup() {
    }

    public StudyGroup(String name, String description, String topicTag, String courseId,
                      String eventId, String creatorId, boolean isPrivate) {
        this.name = name;
        this.description = description;
        this.topicTag = topicTag;
        this.courseId = courseId;
        this.eventId = eventId;
        this.creatorId = creatorId;
        this.isPrivate = isPrivate;
        if (creatorId != null && !creatorId.isBlank()) {
            this.memberIds.add(creatorId);
        }
        this.createdAt = Instant.now();
    }

    public boolean joinMember(String userId) {
        return this.memberIds.add(userId);
    }

    public boolean promoteMentor(String userId) {
        if (!this.memberIds.contains(userId)) {
            return false;
        }
        return this.certifiedMentorIds.add(userId);
    }

    public String getId() { return id; }
    public void setId(String id) { this.id = id; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }
    public String getTopicTag() { return topicTag; }
    public void setTopicTag(String topicTag) { this.topicTag = topicTag; }
    public String getCourseId() { return courseId; }
    public void setCourseId(String courseId) { this.courseId = courseId; }
    public String getEventId() { return eventId; }
    public void setEventId(String eventId) { this.eventId = eventId; }
    public String getCreatorId() { return creatorId; }
    public void setCreatorId(String creatorId) { this.creatorId = creatorId; }
    public Set<String> getMemberIds() { return memberIds; }
    public void setMemberIds(Set<String> memberIds) { this.memberIds = memberIds; }
    public Set<String> getCertifiedMentorIds() { return certifiedMentorIds; }
    public void setCertifiedMentorIds(Set<String> certifiedMentorIds) { this.certifiedMentorIds = certifiedMentorIds; }
    public boolean isPrivate() { return isPrivate; }
    public void setPrivate(boolean isPrivate) { this.isPrivate = isPrivate; }
    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }
}
