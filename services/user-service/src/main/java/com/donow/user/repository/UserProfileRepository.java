package com.donow.user.repository;

import com.donow.user.entity.UserProfile;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;
import java.util.UUID;

public interface UserProfileRepository extends JpaRepository<UserProfile, UUID> {

    Optional<UserProfile> findByEmail(String email);

    @Query("""
            select p from UserProfile p
            where lower(p.displayName) like lower(concat('%', :query, '%'))
               or lower(p.email) like lower(concat(:query, '%'))
            """)
    Page<UserProfile> search(@Param("query") String query, Pageable pageable);
}
