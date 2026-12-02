package com.example.College_Management.entity;

import org.springframework.web.client.RestTemplate;

public class ApiClient {

    public static void main(String[] args) {

        RestTemplate restTemplate = new RestTemplate();

        String url = "http://localhost:5000/students-api/students";

        String response = restTemplate.getForObject(url, String.class);

        System.out.println(response);
    }
}