package com.example.lab4.service;

import com.example.lab4.config.AppConfig.UrlGenerator;
import com.example.lab4.dto.*;
import com.example.lab4.exception.ResourceNotFoundException;
import com.example.lab4.model.Candidate;
import com.example.lab4.model.Poll;
import com.example.lab4.model.VoteReceipt;
import com.example.lab4.repository.PollRepository;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.Arrays;
import java.util.Collection;
import java.util.List;

@Service
public class PollService {

    private final PollRepository pollRepository;
    private UrlGenerator urlGenerator;

    @Autowired
    private ObjectProvider<VoteReceipt> receiptProvider;

    @Autowired
    public PollService(PollRepository pollRepository) {
        this.pollRepository = pollRepository;
    }

    @Autowired
    public void setUrlGenerator(UrlGenerator urlGenerator) {
        this.urlGenerator = urlGenerator;
    }

    public Collection<Poll> getAllPolls() {
        return pollRepository.findAll();
    }

    public Poll getPoll(Long id) {
        return pollRepository.findById(id);
    }

    public Poll createPoll(String title, String ownerName, String candidatesCsv) {
        List<String> names = Arrays.asList(candidatesCsv.split(","));
        return pollRepository.save(title, ownerName, names);
    }

    public String vote(Long pollId, Long candidateId, String voterName) {
        Poll poll = pollRepository.findById(pollId);
        if (poll == null) return "Голосування не знайдено.";
        if (!poll.isActive()) return "Помилка: голосування вже зупинено!";
        if (voterName == null || voterName.isBlank()) return "Введіть ваше ім'я!";

        String cleanName = voterName.trim();
        if (poll.getVotedUsers().contains(cleanName.toLowerCase())) {
            return "Помилка: користувач '" + cleanName + "' вже голосував у цьому опитуванні!";
        }

        for (Candidate c : poll.getCandidates()) {
            if (c.getId().equals(candidateId)) {
                c.incrementVotes();
                poll.getVotedUsers().add(cleanName.toLowerCase());
                VoteReceipt receipt = receiptProvider.getObject();
                return "Голос зараховано! " + receipt.getInfo(cleanName, c.getName());
            }
        }
        return "Претендента не знайдено.";
    }

    public void togglePollStatus(Long pollId) {
        Poll poll = pollRepository.findById(pollId);
        if (poll != null) {
            poll.setActive(!poll.isActive());
        }
    }

    public String getVoteUrl(Long pollId) {
        return urlGenerator.getVoteUrl(pollId);
    }

    public String getResultsUrl(Long pollId) {
        return urlGenerator.getResultsUrl(pollId);
    }

    public Poll getPollOrThrow(Long id) {
        Poll poll = pollRepository.findById(id);
        if (poll == null) {
            throw new ResourceNotFoundException("Голосування з id=" + id + " не знайдено");
        }
        return poll;
    }

    public PagedResponse<PollResponse> findPollsFiltered(Boolean active, String ownerName, String titleQuery, int page, int size) {
        if (page < 0 || size <= 0) {
            throw new IllegalArgumentException("page має бути >= 0, а size > 0");
        }

        List<PollResponse> filtered = pollRepository.findAll().stream()
                .filter(p -> active == null || p.isActive() == active)
                .filter(p -> ownerName == null || ownerName.isBlank()
                        || (p.getOwnerName() != null && p.getOwnerName().equalsIgnoreCase(ownerName.trim())))
                .filter(p -> titleQuery == null || titleQuery.isBlank()
                        || (p.getTitle() != null && p.getTitle().toLowerCase().contains(titleQuery.trim().toLowerCase())))
                .map(PollResponse::from)
                .toList();

        long totalElements = filtered.size();
        int totalPages = (int) Math.ceil((double) totalElements / size);
        int fromIndex = Math.min(page * size, filtered.size());
        int toIndex = Math.min(fromIndex + size, filtered.size());

        List<PollResponse> content = filtered.subList(fromIndex, toIndex);
        return new PagedResponse<>(content, page, size, totalElements, totalPages);
    }

    public PollResponse createPollRest(PollRequest request) {
        Poll poll = pollRepository.save(request.title().trim(), request.ownerName().trim(), request.candidates());
        if (request.active() != null) {
            poll.setActive(request.active());
        }
        return PollResponse.from(poll);
    }

    public PollResponse updatePollFull(Long id, PollRequest request) {
        Poll poll = getPollOrThrow(id);
        poll.setTitle(request.title().trim());
        poll.setOwnerName(request.ownerName().trim());
        poll.setActive(request.active() != null ? request.active() : true);
        poll.setCandidates(pollRepository.buildCandidates(request.candidates()));
        poll.getVotedUsers().clear();
        return PollResponse.from(poll);
    }

    public void deletePoll(Long id) {
        if (!pollRepository.deleteById(id)) {
            throw new ResourceNotFoundException("Голосування з id=" + id + " не знайдено");
        }
    }

    public PollResponse applyMergePatch(Long id, PollMergePatchRequest patch) {
        Poll poll = getPollOrThrow(id);
        if (patch.title() != null) {
            if (patch.title().isBlank()) {
                throw new IllegalArgumentException("Назва не може бути порожньою");
            }
            poll.setTitle(patch.title().trim());
        }
        if (patch.ownerName() != null) {
            if (patch.ownerName().isBlank()) {
                throw new IllegalArgumentException("Ім'я автора не може бути порожнім");
            }
            poll.setOwnerName(patch.ownerName().trim());
        }
        if (patch.active() != null) {
            poll.setActive(patch.active());
        }
        return PollResponse.from(poll);
    }

    public PollResponse applyJsonPatch(Long id, List<JsonPatchOperation> operations) {
        Poll poll = getPollOrThrow(id);
        if (operations == null || operations.isEmpty()) {
            throw new IllegalArgumentException("Список операцій порожній");
        }

        for (JsonPatchOperation op : operations) {
            String operation = op.op().toLowerCase();
            String path = op.path();

            switch (operation) {
                case "replace" -> applyReplace(poll, path, op.value());
                case "test" -> applyTest(poll, path, op.value());
                case "remove" -> {
                    if ("/ownerName".equals(path)) {
                        poll.setOwnerName("Анонім");
                    } else {
                        throw new IllegalArgumentException("Поле " + path + " не можна видалити");
                    }
                }
                default -> throw new IllegalArgumentException("Невідома операція: " + op.op());
            }
        }
        return PollResponse.from(poll);
    }

    private void applyReplace(Poll poll, String path, Object value) {
        if (value == null) {
            throw new IllegalArgumentException("Для replace потрібне поле value");
        }
        switch (path) {
            case "/title" -> {
                String str = value.toString().trim();
                if (str.isEmpty()) throw new IllegalArgumentException("Назва не може бути порожньою");
                poll.setTitle(str);
            }
            case "/ownerName" -> {
                String str = value.toString().trim();
                if (str.isEmpty()) throw new IllegalArgumentException("Ім'я автора не може бути порожнім");
                poll.setOwnerName(str);
            }
            case "/active" -> {
                if (value instanceof Boolean b) {
                    poll.setActive(b);
                } else if ("true".equalsIgnoreCase(value.toString()) || "false".equalsIgnoreCase(value.toString())) {
                    poll.setActive(Boolean.parseBoolean(value.toString()));
                } else {
                    throw new IllegalArgumentException("Для /active треба true або false");
                }
            }
            default -> throw new IllegalArgumentException("Невідомий шлях: " + path);
        }
    }

    private void applyTest(Poll poll, String path, Object value) {
        Object actual = switch (path) {
            case "/title" -> poll.getTitle();
            case "/ownerName" -> poll.getOwnerName();
            case "/active" -> poll.isActive();
            default -> throw new IllegalArgumentException("Невідомий шлях: " + path);
        };
        if (value == null || !actual.toString().equals(value.toString())) {
            throw new IllegalArgumentException("Перевірка test не пройшла для " + path);
        }
    }

    public String voteRest(Long pollId, VoteRequest request) {
        Poll poll = getPollOrThrow(pollId);
        if (!poll.isActive()) {
            throw new IllegalArgumentException("Голосування вже закрито");
        }
        String cleanName = request.voterName().trim();
        if (poll.getVotedUsers().contains(cleanName.toLowerCase())) {
            throw new IllegalArgumentException("Користувач '" + cleanName + "' вже голосував");
        }
        for (Candidate c : poll.getCandidates()) {
            if (c.getId().equals(request.candidateId())) {
                c.incrementVotes();
                poll.getVotedUsers().add(cleanName.toLowerCase());
                VoteReceipt receipt = receiptProvider.getObject();
                return receipt.getInfo(cleanName, c.getName());
            }
        }
        throw new ResourceNotFoundException("Кандидата з id=" + request.candidateId() + " не знайдено");
    }
}