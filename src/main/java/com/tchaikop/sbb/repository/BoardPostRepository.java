package com.tchaikop.sbb.repository;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import com.tchaikop.sbb.entity.BoardPost;

public interface BoardPostRepository extends JpaRepository<BoardPost, Long> {
    Page<BoardPost> findByCategoryOrderByIdDesc(String category, Pageable pageable);
}