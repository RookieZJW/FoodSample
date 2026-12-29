package com.campus.sample.service;

public interface FileStorageService {
    String save(byte[] bytes, String filename);
    byte[] read(String filename);
}
