package com.campus.sample.common;

import jakarta.validation.ConstraintViolationException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.DisabledException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.multipart.MaxUploadSizeExceededException;

@RestControllerAdvice
public class GlobalExceptionHandler {

    @ExceptionHandler(BizException.class)
    public org.springframework.http.ResponseEntity<Result<Void>> handleBiz(BizException e) {
        return org.springframework.http.ResponseEntity.status(e.getCode())
                .body(Result.fail(e.getCode(), e.getMessage()));
    }

    @ExceptionHandler({MethodArgumentNotValidException.class, ConstraintViolationException.class})
    public Result<Void> handleValidation(Exception e) {
        String msg = e instanceof MethodArgumentNotValidException ex
                ? ex.getBindingResult().getFieldErrors().stream()
                    .map(f -> f.getField() + ": " + f.getDefaultMessage())
                    .findFirst().orElse("参数校验失败")
                : "参数校验失败";
        return Result.fail(400, msg);
    }

    @ExceptionHandler(AccessDeniedException.class)
    public org.springframework.http.ResponseEntity<Result<Void>> handleDenied(AccessDeniedException e) {
        return org.springframework.http.ResponseEntity.status(403).body(Result.fail(403, "无权执行该操作"));
    }

    @ExceptionHandler(DisabledException.class)
    public org.springframework.http.ResponseEntity<Result<Void>> handleDisabled(DisabledException e) {
        return org.springframework.http.ResponseEntity.status(403).body(Result.fail(403, "账号已停用，请联系系统管理员"));
    }

    @ExceptionHandler(BadCredentialsException.class)
    public org.springframework.http.ResponseEntity<Result<Void>> handleBadCredentials(BadCredentialsException e) {
        return org.springframework.http.ResponseEntity.status(401).body(Result.fail(401, "账号或密码错误"));
    }

    @ExceptionHandler(MaxUploadSizeExceededException.class)
    public Result<Void> handleUpload(MaxUploadSizeExceededException e) {
        return Result.fail(400, "上传文件超过大小限制");
    }

    @ExceptionHandler(Exception.class)
    public Result<Void> handleOther(Exception e) {
        e.printStackTrace();
        return Result.fail(500, "服务异常：" + e.getMessage());
    }
}
