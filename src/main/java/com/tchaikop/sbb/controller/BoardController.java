package com.tchaikop.sbb.controller;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import com.tchaikop.sbb.entity.BoardComment;
import com.tchaikop.sbb.entity.BoardPost;
import com.tchaikop.sbb.entity.SiteUser;
import com.tchaikop.sbb.repository.BoardCommentRepository;
import com.tchaikop.sbb.repository.BoardPostRepository;
import com.tchaikop.sbb.repository.SiteUserRepository;
import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/api/board")
@RequiredArgsConstructor
public class BoardController {

    private final BoardPostRepository postRepository;
    private final BoardCommentRepository commentRepository;
    private final SiteUserRepository userRepository;

    // 1. 게시글 목록 조회 (카테고리별 최신순 10개 기본 페이징)
    @GetMapping
    public ResponseEntity<?> getPostList(
            @RequestParam(name = "category", defaultValue = "FREE") String category,
            @RequestParam(name = "page", defaultValue = "0") int page,
            @RequestParam(name = "size", defaultValue = "10") int size) {

        String targetCategory = category.toUpperCase();
        Pageable pageable = PageRequest.of(page, size);
        Page<BoardPost> postPage = postRepository.findByCategoryOrderByIdDesc(targetCategory, pageable);

        var content = postPage.getContent().stream().map(post -> {
            Map<String, Object> item = new HashMap<>();
            item.put("id", post.getId());
            item.put("category", post.getCategory());
            item.put("title", post.getTitle());
            item.put("authorUsername", post.getAuthor().getUsername());
            item.put("authorNickname", post.getAuthor().getNickname());
            item.put("viewCount", post.getViewCount());
            item.put("commentCount", post.getComments().size());
            item.put("createdAt", post.getCreatedAt());
            return item;
        }).toList();

        return ResponseEntity.ok(Map.of(
            "content", content,
            "currentPage", postPage.getNumber(),
            "totalPages", postPage.getTotalPages(),
            "totalElements", postPage.getTotalElements(),
            "size", postPage.getSize()
        ));
    }

    // 2. 게시글 상세 조회 + 조회수 증가 + 계층형 대댓글 트리 반환
    @GetMapping("/{id}")
    @Transactional
    public ResponseEntity<?> getPostDetail(@PathVariable("id") Long id) {
        BoardPost post = postRepository.findById(id).orElse(null);
        if (post == null) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND).body(Map.of("message", "게시글을 찾을 수 없습니다."));
        }

        post.setViewCount(post.getViewCount() + 1);

        List<BoardComment> rootComments = commentRepository.findByPostIdAndParentIsNullOrderByIdAsc(id);
        var commentTree = rootComments.stream()
            .map(this::toCommentMap)
            .toList();

        Map<String, Object> result = new HashMap<>();
        result.put("id", post.getId());
        result.put("category", post.getCategory());
        result.put("title", post.getTitle());
        result.put("content", post.getContent());
        result.put("authorUsername", post.getAuthor().getUsername());
        result.put("authorNickname", post.getAuthor().getNickname());
        result.put("viewCount", post.getViewCount());
        result.put("createdAt", post.getCreatedAt());
        result.put("updatedAt", post.getUpdatedAt());
        result.put("comments", commentTree);

        return ResponseEntity.ok(result);
    }

    // 3. 게시글 작성 (NOTICE는 ADMIN만 허용, FREE는 로그인 회원 모두 허용)
    @PostMapping
    @Transactional
    public ResponseEntity<?> createPost(
            @RequestBody Map<String, String> req,
            @RequestHeader(value = "X-Auth-Username", required = false) String headerUsername,
            Authentication authentication) {

        SiteUser user = getAuthenticatedUser(authentication, headerUsername);
        if (user == null) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(Map.of("message", "로그인이 필요합니다."));
        }

        String category = req.getOrDefault("category", "FREE").trim().toUpperCase();
        String title = req.getOrDefault("title", "").trim();
        String content = req.getOrDefault("content", "").trim();

        if (!"NOTICE".equals(category) && !"FREE".equals(category)) {
            return ResponseEntity.badRequest().body(Map.of("message", "잘못된 게시판 카테고리입니다."));
        }
        if ("NOTICE".equals(category) && !"ADMIN".equals(user.getRole())) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body(Map.of("message", "공지사항은 관리자만 작성할 수 있습니다."));
        }
        if (title.isEmpty() || content.isEmpty()) {
            return ResponseEntity.badRequest().body(Map.of("message", "제목과 내용을 모두 입력해 주세요."));
        }

        BoardPost post = BoardPost.builder()
            .category(category)
            .title(title)
            .content(content)
            .author(user)
            .viewCount(0)
            .build();

        BoardPost saved = postRepository.save(post);
        return ResponseEntity.ok(Map.of(
            "message", "게시글이 등록되었습니다.",
            "id", saved.getId(),
            "category", saved.getCategory()
        ));
    }

    // 4. 게시글 수정 (작성자 본인 또는 ADMIN만 허용)
    @PutMapping("/{id}")
    @Transactional
    public ResponseEntity<?> updatePost(
            @PathVariable("id") Long id,
            @RequestBody Map<String, String> req,
            @RequestHeader(value = "X-Auth-Username", required = false) String headerUsername,
            Authentication authentication) {

        SiteUser user = getAuthenticatedUser(authentication, headerUsername);
        if (user == null) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(Map.of("message", "로그인이 필요합니다."));
        }

        BoardPost post = postRepository.findById(id).orElse(null);
        if (post == null) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND).body(Map.of("message", "게시글을 찾을 수 없습니다."));
        }

        boolean isAuthor = post.getAuthor().getId().equals(user.getId());
        boolean isAdmin = "ADMIN".equals(user.getRole());
        if (!isAuthor && !isAdmin) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body(Map.of("message", "수정 권한이 없습니다."));
        }

        String title = req.getOrDefault("title", "").trim();
        String content = req.getOrDefault("content", "").trim();
        if (title.isEmpty() || content.isEmpty()) {
            return ResponseEntity.badRequest().body(Map.of("message", "제목과 내용을 모두 입력해 주세요."));
        }

        post.setTitle(title);
        post.setContent(content);
        return ResponseEntity.ok(Map.of("message", "게시글이 수정되었습니다."));
    }

    // 5. 게시글 삭제 (작성자 본인 또는 ADMIN만 허용)
    @DeleteMapping("/{id}")
    @Transactional
    public ResponseEntity<?> deletePost(
            @PathVariable("id") Long id,
            @RequestHeader(value = "X-Auth-Username", required = false) String headerUsername,
            Authentication authentication) {

        SiteUser user = getAuthenticatedUser(authentication, headerUsername);
        if (user == null) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(Map.of("message", "로그인이 필요합니다."));
        }

        BoardPost post = postRepository.findById(id).orElse(null);
        if (post == null) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND).body(Map.of("message", "게시글을 찾을 수 없습니다."));
        }

        boolean isAuthor = post.getAuthor().getId().equals(user.getId());
        boolean isAdmin = "ADMIN".equals(user.getRole());
        if (!isAuthor && !isAdmin) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body(Map.of("message", "삭제 권한이 없습니다."));
        }

        postRepository.delete(post);
        return ResponseEntity.ok(Map.of("message", "게시글이 삭제되었습니다."));
    }

    // 6. 댓글 및 대댓글 작성 (parentId가 있으면 대댓글, 없으면 일반 댓글)
    @PostMapping("/{postId}/comments")
    @Transactional
    public ResponseEntity<?> addComment(
            @PathVariable("postId") Long postId,
            @RequestBody Map<String, Object> req,
            @RequestHeader(value = "X-Auth-Username", required = false) String headerUsername,
            Authentication authentication) {

        SiteUser user = getAuthenticatedUser(authentication, headerUsername);
        if (user == null) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(Map.of("message", "로그인이 필요합니다."));
        }

        BoardPost post = postRepository.findById(postId).orElse(null);
        if (post == null) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND).body(Map.of("message", "게시글을 찾을 수 없습니다."));
        }

        String content = req.get("content") != null ? req.get("content").toString().trim() : "";
        if (content.isEmpty()) {
            return ResponseEntity.badRequest().body(Map.of("message", "댓글 내용을 입력해 주세요."));
        }

        BoardComment parentComment = null;
        if (req.get("parentId") != null && !req.get("parentId").toString().isBlank()) {
            Long parentId = Long.valueOf(req.get("parentId").toString());
            parentComment = commentRepository.findById(parentId).orElse(null);
            if (parentComment == null) {
                return ResponseEntity.badRequest().body(Map.of("message", "부모 댓글을 찾을 수 없습니다."));
            }
        }

        BoardComment comment = BoardComment.builder()
            .content(content)
            .post(post)
            .author(user)
            .parent(parentComment)
            .build();

        commentRepository.save(comment);
        return ResponseEntity.ok(Map.of("message", "댓글이 등록되었습니다."));
    }

    // 7. 댓글/대댓글 삭제 (작성자 본인 또는 ADMIN만 허용)
    @DeleteMapping("/comments/{commentId}")
    @Transactional
    public ResponseEntity<?> deleteComment(
            @PathVariable("commentId") Long commentId,
            @RequestHeader(value = "X-Auth-Username", required = false) String headerUsername,
            Authentication authentication) {

        SiteUser user = getAuthenticatedUser(authentication, headerUsername);
        if (user == null) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(Map.of("message", "로그인이 필요합니다."));
        }

        BoardComment comment = commentRepository.findById(commentId).orElse(null);
        if (comment == null) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND).body(Map.of("message", "댓글을 찾을 수 없습니다."));
        }

        boolean isAuthor = comment.getAuthor().getId().equals(user.getId());
        boolean isAdmin = "ADMIN".equals(user.getRole());
        if (!isAuthor && !isAdmin) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body(Map.of("message", "댓글 삭제 권한이 없습니다."));
        }

        commentRepository.delete(comment);
        return ResponseEntity.ok(Map.of("message", "댓글이 삭제되었습니다."));
    }

    private SiteUser getAuthenticatedUser(Authentication authentication, String headerUsername) {
        if (authentication != null && authentication.isAuthenticated()
                && !"anonymousUser".equals(authentication.getPrincipal())) {
            SiteUser user = userRepository.findByUsername(authentication.getName()).orElse(null);
            if (user != null) {
                return user;
            }
        }
        if (headerUsername != null && !headerUsername.isBlank()) {
            return userRepository.findByUsername(headerUsername.trim()).orElse(null);
        }
        return null;
    }

    private Map<String, Object> toCommentMap(BoardComment comment) {
        Map<String, Object> map = new HashMap<>();
        map.put("id", comment.getId());
        map.put("content", comment.getContent());
        map.put("authorUsername", comment.getAuthor().getUsername());
        map.put("authorNickname", comment.getAuthor().getNickname());
        map.put("createdAt", comment.getCreatedAt());
        map.put("children", comment.getChildren().stream().map(this::toCommentMap).toList());
        return map;
    }
}