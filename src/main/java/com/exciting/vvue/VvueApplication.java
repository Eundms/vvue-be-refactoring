package com.exciting.vvue;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableAsync;

@EnableAsync
@SpringBootApplication
public class VvueApplication {

  public static void main(String[] args) {
    SpringApplication.run(VvueApplication.class, args);
  }

}
