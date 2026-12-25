package com.momo.server.domain.concert.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Table(name = "concerts")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Concert {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, columnDefinition = "text")
    private String title;

    @Column(nullable = false, columnDefinition = "text")
    private String venue;

    @Column(name = "poster_url", columnDefinition = "text")
    private String posterUrl;

    @Column(name = "source_key", unique = true, length = 200)
    private String sourceKey;

    public Concert(String title, String venue, String posterUrl, String sourceKey) {
        this.title = title;
        this.venue = venue;
        this.posterUrl = posterUrl;
        this.sourceKey = sourceKey;
    }
}
