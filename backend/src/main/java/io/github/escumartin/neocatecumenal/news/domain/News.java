package io.github.escumartin.neocatecumenal.news.domain;

import java.time.Instant;
import java.util.Objects;
import java.util.Optional;

public final class News {

    private final NewsId id;
    private final NewsAuthor author;
    private final Instant publishedAt;
    private NewsTitle title;
    private NewsBody body;
    private Instant editedAt;
    private long version;

    private News(NewsId id, NewsAuthor author, NewsTitle title, NewsBody body, Instant publishedAt,
            Instant editedAt, long version) {
        this.id = Objects.requireNonNull(id);
        this.author = Objects.requireNonNull(author);
        this.title = Objects.requireNonNull(title);
        this.body = Objects.requireNonNull(body);
        this.publishedAt = Objects.requireNonNull(publishedAt);
        this.editedAt = editedAt;
        this.version = version;
    }

    public static News publish(NewsId id, NewsAuthor author, NewsTitle title, NewsBody body, Instant now) {
        return new News(id, author, title, body, now, null, 0);
    }

    public static News restore(NewsId id, NewsAuthor author, NewsTitle title, NewsBody body, Instant publishedAt,
            Optional<Instant> editedAt, long version) {
        return new News(id, author, title, body, publishedAt, editedAt.orElse(null), version);
    }

    public boolean edit(long expectedVersion, NewsTitle newTitle, NewsBody newBody, Instant now) {
        if (expectedVersion != version) {
            throw new ConcurrentModification();
        }
        if (title.equals(newTitle) && body.equals(newBody)) {
            return false;
        }
        title = newTitle;
        body = newBody;
        editedAt = now;
        version++;
        return true;
    }

    public boolean isExpired(Instant cutoff) {
        return publishedAt.isBefore(cutoff);
    }

    public NewsId id() {
        return id;
    }

    public NewsAuthor author() {
        return author;
    }

    public NewsTitle title() {
        return title;
    }

    public NewsBody body() {
        return body;
    }

    public Instant publishedAt() {
        return publishedAt;
    }

    public Optional<Instant> editedAt() {
        return Optional.ofNullable(editedAt);
    }

    public long version() {
        return version;
    }
}
