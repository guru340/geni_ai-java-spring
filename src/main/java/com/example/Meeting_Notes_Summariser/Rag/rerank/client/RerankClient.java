package com.example.Meeting_Notes_Summariser.Rag.rerank.client;

import com.example.Meeting_Notes_Summariser.Rag.rerank.exception.ReRankerException;

import java.util.List;

public interface RerankClient {
    double[] score(String query, List<String> documents) throws ReRankerException;
}
