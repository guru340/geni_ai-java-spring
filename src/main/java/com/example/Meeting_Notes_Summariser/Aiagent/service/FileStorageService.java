package com.example.Meeting_Notes_Summariser.Aiagent.service;

import org.apache.hc.client5.http.entity.mime.MultipartPart;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;

public interface FileStorageService {
    //TO saving the file
    String save(MultipartFile file) throws IOException;
// To get the path of file
    String resolve(String fileName);
}
