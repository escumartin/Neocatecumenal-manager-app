package io.github.escumartin.neocatecumenal.news.infrastructure.out.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "news")
class NewsEntity {

    @Id
    UUID id;

    @Column(name = "author_community_id")
    UUID authorCommunityId;

    @Column(nullable = false, length = 120)
    String title;

    @Column(nullable = false, length = 4000)
    String body;

    @Column(name = "published_at", nullable = false)
    Instant publishedAt;

    @Column(name = "edited_at")
    Instant editedAt;

    @Version
    Long version;

    protected NewsEntity() {
    }
}
