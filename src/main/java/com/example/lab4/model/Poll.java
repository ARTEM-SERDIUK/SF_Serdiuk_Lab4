package com.example.lab4.model;

import java.util.*;

public class Poll {
    private Long id;
    private String title;
    private String ownerName;
    private boolean active = true;
    private List<Candidate> candidates = new ArrayList<>();
    private Set<String> votedUsers = new HashSet<>();

    public Poll(Long id, String title, String ownerName, List<Candidate> candidates) {
        this.id = id;
        this.title = title;
        this.ownerName = ownerName;
        this.candidates = candidates;
    }

    public Long getId() { return id; }
    public String getTitle() { return title; }
    public void setTitle(String title) { this.title = title; }
    public String getOwnerName() { return ownerName; }
    public void setOwnerName(String ownerName) { this.ownerName = ownerName; }
    public boolean isActive() { return active; }
    public void setActive(boolean active) { this.active = active; }
    public List<Candidate> getCandidates() { return candidates; }
    public void setCandidates(List<Candidate> candidates) { this.candidates = candidates; }
    public Set<String> getVotedUsers() { return votedUsers; }
}