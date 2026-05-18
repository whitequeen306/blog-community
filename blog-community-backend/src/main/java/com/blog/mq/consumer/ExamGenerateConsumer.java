package com.blog.mq.consumer;

import com.blog.config.PracticePaperGenerateExecutorConfig;
import com.blog.config.RabbitMQConfig;
import com.blog.mq.dto.ExamGenerateMessage;
import com.blog.service.PracticeService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
@Slf4j
public class ExamGenerateConsumer {

    private final PracticeService practiceService;

    @RabbitListener(
            queues = RabbitMQConfig.EXAM_QUEUE,
            containerFactory = PracticePaperGenerateExecutorConfig.EXAM_LISTENER_CONTAINER_FACTORY)
    public void onMessage(ExamGenerateMessage payload) {
        log.info("收到 AI 出卷消息, paperId={}, userId={}", payload.getPaperId(), payload.getUserId());
        boolean processed = practiceService.processPaperGeneration(payload);
        if (processed) {
            log.info("AI 出卷消费完成（已执行出卷流程）, paperId={}", payload.getPaperId());
        } else {
            log.info("AI 出卷消息已确认（幂等跳过，多为重启后消费历史队列消息）, paperId={}",
                    payload.getPaperId());
        }
    }

    @RabbitListener(queues = RabbitMQConfig.EXAM_DLX_QUEUE, containerFactory = "rabbitListenerContainerFactory")
    public void onDlx(ExamGenerateMessage payload) {
        log.error("AI 出卷消息进入死信队列, paperId={}, userId={}", payload.getPaperId(), payload.getUserId());
    }
}
