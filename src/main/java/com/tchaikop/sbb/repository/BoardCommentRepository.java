package com.tchaikop.sbb.repository;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import com.tchaikop.sbb.entity.BoardComment;

public interface BoardCommentRepository extends JpaRepository<BoardComment, Long> {
    List<BoardComment> findByPostIdAndParentIsNullOrderByIdAsc(Long postId);
}