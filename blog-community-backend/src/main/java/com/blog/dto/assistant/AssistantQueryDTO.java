package com.blog.dto.assistant;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;

@Data
public class AssistantQueryDTO {
    /** 为空则自动新建会话 */
    private Long sessionId;

    @NotBlank(message = "请输入要问的问题")
    private String question;
}
