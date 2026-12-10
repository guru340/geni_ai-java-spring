package com.example.Meeting_Notes_Summariser.Aiagent.service.Impl;

import com.example.Meeting_Notes_Summariser.Aiagent.service.FileStorageService;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;

public class FileStorageServiceImpl implements FileStorageService {
    @Override
    public String save(MultipartFile file) throws IOException {
        return "";
    }

    @Override
    public String resolve(String fileName) {
        return "";
    }
}
