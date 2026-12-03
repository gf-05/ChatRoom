package com.example.chat.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.mongodb.repository.MongoRepository;

import com.example.chat.entity.User;

/**
 * users 集合数据访问接口（设计文档 4.1.1、附录 A 索引）。
 */
public interface UserRepository extends MongoRepository<User, String> {

    /** 按用户名查询；配合 uk_users_username 唯一索引。 */
    Optional<User> findByUsername(String username);

    /** 注册时检查用户名唯一性（设计文档 2.4 用户注册登录）。 */
    boolean existsByUsername(String username);

    /**
     * 用户搜索：按用户名或昵称模糊匹配，最多 20 条。
     * 命中 idx_users_nickname 或 uk_users_username 索引。
     */
    List<User> findTop20ByUsernameContainingIgnoreCaseOrNicknameContainingIgnoreCase(
            String username, String nickname);

    /** 管理后台：按用户名或昵称分页查询（设计文档 2.2 系统管理模块）。 */
    Page<User> findByUsernameContainingIgnoreCaseOrNicknameContainingIgnoreCase(
            String username, String nickname, Pageable pageable);

    /** 管理后台：按状态统计用户数量。 */
    long countByStatus(com.example.chat.entity.UserStatus status);
}
