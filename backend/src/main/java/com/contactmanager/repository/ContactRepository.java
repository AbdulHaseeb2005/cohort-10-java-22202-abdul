package com.contactmanager.repository;

import com.contactmanager.entity.Contact;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface ContactRepository extends JpaRepository<Contact, Long> {

    List<Contact> findAllByUserId(Long userId);

    Optional<Contact> findByIdAndUserId(Long id, Long userId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select c from Contact c where c.id = :id and c.user.id = :userId")
    Optional<Contact> findByIdAndUserIdForUpdate(@Param("id") Long id,
                                                 @Param("userId") Long userId);

    @Query("""
            select c from Contact c
            where c.user.id = :userId
              and (
                locate(lower(:search), lower(c.firstName)) > 0
                or locate(lower(:search), lower(c.lastName)) > 0
                or locate(lower(:search), lower(concat(c.firstName, concat(' ', c.lastName)))) > 0
                or locate(lower(:search), lower(concat(c.lastName, concat(' ', c.firstName)))) > 0
              )
            order by c.lastName, c.firstName
            """)
    List<Contact> searchByUserId(@Param("userId") Long userId, @Param("search") String search);

    Page<Contact> findByUserId(Long userId, Pageable pageable);

    List<Contact> findByUserIdAndIdGreaterThanOrderByIdAsc(Long userId, Long id, Pageable pageable);

    @Query("""
            select c from Contact c
            where c.user.id = :userId
              and (
                locate(lower(:search), lower(c.firstName)) > 0
                or locate(lower(:search), lower(c.lastName)) > 0
                or locate(lower(:search), lower(concat(c.firstName, concat(' ', c.lastName)))) > 0
                or locate(lower(:search), lower(concat(c.lastName, concat(' ', c.firstName)))) > 0
              )
            order by c.lastName, c.firstName, c.id
            """)
    Page<Contact> searchPageByUserId(@Param("userId") Long userId,
                                     @Param("search") String search,
                                     Pageable pageable);
}
