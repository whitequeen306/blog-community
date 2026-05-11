package com.blog.config;

import cn.dev33.satoken.exception.NotLoginException;
import com.blog.dto.Result;
import jakarta.validation.ConstraintViolationException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import org.springframework.http.ResponseEntity;

@RestControllerAdvice
@Slf4j
public class GlobalExceptionHandler {
    /**
     * 统一处理未登录异常，返回 401。
     */
    @ExceptionHandler(NotLoginException.class)
    public ResponseEntity<Result<Void>> notLogin(NotLoginException e) {
        return ResponseEntity.status(401).body(new Result<>(401, "未登录", null));
    }

    /**
     * 处理请求体参数校验失败。
     */
    @ExceptionHandler(MethodArgumentNotValidException.class)
    public Result<Void> methodArgumentNotValid(MethodArgumentNotValidException e) {
        String msg = e.getBindingResult().getAllErrors().isEmpty()
                ? "PARAM_INVALID"
                : e.getBindingResult().getAllErrors().get(0).getDefaultMessage();
        return Result.error(400, msg);
    }

    /**
     * 处理路径参数/查询参数校验失败。
     */
    @ExceptionHandler(ConstraintViolationException.class)
    public Result<Void> constraintViolation(ConstraintViolationException e) {
        return Result.error(400, e.getMessage());
    }

    /**
     * 处理上传文件大小超限异常。
     */
    @ExceptionHandler(MaxUploadSizeExceededException.class)
    public Result<Void> maxUploadSizeExceeded(MaxUploadSizeExceededException e) {
        return Result.error(400, "上传文件过大，请上传不超过 20MB 的文件");
    }

    /**
     * 兜底处理其它未捕获异常。
     */
    @ExceptionHandler(Exception.class)
    public Result<Void> ex(Exception e) {
        log.error("Unhandled server exception", e);
        return Result.error(500, "服务器开小差了，请稍后重试");
    }
}
