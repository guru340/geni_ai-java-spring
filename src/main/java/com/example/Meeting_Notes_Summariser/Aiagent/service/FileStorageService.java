package com.example.Meeting_Notes_Summariser.Aiagent.service;


import com.example.Meeting_Notes_Summariser.Aiagent.exception.SecurityReviewAgentException;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.file.Path;

public interface FileStorageService {
    //TO saving the file
    String save(MultipartFile file) throws SecurityReviewAgentException;
// To get the path of file
    Path resolve(String fileName);
}
