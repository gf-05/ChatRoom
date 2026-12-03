package com.example.chat.repository;

import org.springframework.data.mongodb.repository.MongoRepository;

import com.example.chat.entity.LobbyMessage;

/** 公共大厅消息基础数据访问接口。 */
public interface LobbyMessageRepository extends MongoRepository<LobbyMessage, String> {
}
