package com.genai.posture.service;

import org.springframework.stereotype.Service;

import java.util.Map;

public interface PostureService {
    Map<String,Object> getPosture(String serviceId,String env);
}
