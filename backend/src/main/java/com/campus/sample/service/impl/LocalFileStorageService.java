package com.campus.sample.service.impl;

import com.campus.sample.common.BizException;
import com.campus.sample.service.FileStorageService;
import org.springframework.stereotype.Service;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;

@Service
public class LocalFileStorageService implements FileStorageService {
    private final Path dir = Paths.get(System.getProperty("user.dir"), "data", "evidence");

    @Override
    public String save(byte[] bytes, String filename) {
        try {
            Files.createDirectories(dir);
            Path target = dir.resolve(filename);
            Files.write(target, bytes);
            return "/api/files/" + filename;
        } catch (Exception e) {
            throw new BizException(500, "保存留证图片失败：" + e.getMessage());
        }
    }

    @Override
    public byte[] read(String filename) {
        try {
            Path target = dir.resolve(filename).normalize();
            if (!target.startsWith(dir.normalize()) || !Files.exists(target)) {
                throw new BizException(404, "文件不存在");
            }
            return Files.readAllBytes(target);
        } catch (BizException e) {
            throw e;
        } catch (Exception e) {
            throw new BizException(500, "读取留证图片失败");
        }
    }
}
