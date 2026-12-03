package com.example.chat.entity;

/**
 * 消息类型（设计文档 2.3 可扩展性要求：为群聊、图片消息、文件传输预留扩展空间，本期仅实现 TEXT）。
 */
public enum MessageType {

    /** 文本消息，本期唯一实现的类型。 */
    TEXT
}
