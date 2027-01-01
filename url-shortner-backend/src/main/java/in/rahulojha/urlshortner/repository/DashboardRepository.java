package in.rahulojha.urlshortner.repository;

import in.rahulojha.urlshortner.dto.DashboardLink;
import in.rahulojha.urlshortner.entity.UrlMapping;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;

public interface DashboardRepository extends Repository<UrlMapping, Long> {
    // LOCATE treats % and _ literally. The destination is mapped as a LOB.
    @Query("""
            select new in.rahulojha.urlshortner.dto.DashboardLink(
                m.id, m.shortKey, m.destinationUrl, m.createdAt, m.clickCount, m.active, m.deleted, m.expiresAt)
            from UrlMapping m
            where m.user.id = :ownerId and (
                :term = ''
                or locate(lower(:term), lower(m.shortKey)) > 0
                or locate(lower(:term), lower(cast(m.destinationUrl as string))) > 0)
            """)
    Page<DashboardLink> search(Long ownerId, String term, Pageable pageable);
}
