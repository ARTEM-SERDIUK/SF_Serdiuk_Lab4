package com.example.lab4.model;

public class Candidate {
    private Long id;
    private String name;
    private int votesCount;

    public Candidate(Long id, String name) {
        this.id = id;
        this.name = name;
        this.votesCount = 0;
    }

    public Long getId() { return id; }
    public String getName() { return name; }
    public int getVotesCount() { return votesCount; }
    public void incrementVotes() { this.votesCount++; }
}