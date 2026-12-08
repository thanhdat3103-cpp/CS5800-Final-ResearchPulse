package edu.cs5800.researchpulse;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableScheduling
public class ResearchPulse {
    public static void main(String[] args) { SpringApplication.run(ResearchPulse.class, args); }
}
