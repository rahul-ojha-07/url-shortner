package in.rahulojha.urlshortner.entity;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.CreationTimestamp;

import java.io.Serializable;
import java.time.Instant;
import java.util.List;

@Entity
@Table(name = "url_mapping", indexes = {
        @Index(name = "idx_short_key", columnList = "shortKey", unique = true)
})
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class UrlMapping implements Serializable {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true, length = 10)
    private String shortKey;

    @Lob
    @Column(nullable = false, columnDefinition = "TEXT")
    private String destinationUrl;

    @CreationTimestamp
    @Column(updatable = false)
    private Instant createdAt;

    private Instant expiresAt;

    @Builder.Default
    @Column(nullable = false, columnDefinition = "boolean default true")
    private boolean active = true;

    @Column(nullable = false, columnDefinition = "boolean default false")
    private boolean deleted;

    // Only link mutations advance this value. Recording clicks must not invalidate redirects.
    @JsonIgnore
    @Column(nullable = false)
    private long redirectRevision;

    @Column(nullable = false)
    @Builder.Default
    private Long clickCount = 0L;

    @OneToMany(mappedBy = "urlMapping", cascade = CascadeType.ALL, orphanRemoval = true)
    @JsonIgnore
    private List<ClickEvent> clickEvents;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id")
    @JsonIgnore
    private User user;
}
