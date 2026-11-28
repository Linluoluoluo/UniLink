package com.unilink.server.service.buddy;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.springframework.stereotype.Service;

/** Deterministic cold-start policy using the exact production features consumed by the trainable policy. */
@Service
public class HeuristicBuddyMatchingPolicy implements BuddyMatchingPolicy {
    @Override public String name() { return "heuristic-v1"; }

    @Override
    public List<CandidateProposal> propose(Long schoolId, List<MatchingEntity> entities, int limit) {
        List<PairScore> pairs = new ArrayList<>();
        for (int leftIndex = 0; leftIndex < entities.size(); leftIndex++) {
            for (int rightIndex = leftIndex + 1; rightIndex < entities.size(); rightIndex++) {
                MatchingEntity left = entities.get(leftIndex);
                MatchingEntity right = entities.get(rightIndex);
                PairScore pair = pair(left, right);
                if (pair != null) pairs.add(pair);
            }
        }
        pairs.sort(Comparator.comparingDouble(PairScore::score).reversed());
        List<CandidateProposal> result = new ArrayList<>();
        for (PairScore seed : pairs) {
            List<MatchingEntity> members = new ArrayList<>(List.of(seed.left(), seed.right()));
            int capacity = Math.min(seed.left().maximumPeople(), seed.right().maximumPeople());
            int target = Math.max(seed.left().minimumPeople(), seed.right().minimumPeople());
            for (MatchingEntity candidate : entities) {
                if (members.size() >= capacity || members.size() >= target) break;
                if (members.stream().anyMatch(member -> member.ownerId().equals(candidate.ownerId()))) continue;
                if ("POST".equals(candidate.entityType())
                        && members.stream().filter(member -> "POST".equals(member.entityType())).count() >= 3) continue;
                boolean compatible = true;
                for (MatchingEntity member : members) {
                    if (pair(member, candidate) == null) { compatible = false; break; }
                }
                if (!compatible) continue;
                members.add(candidate);
                capacity = Math.min(capacity, candidate.maximumPeople());
                target = Math.max(target, candidate.minimumPeople());
            }
            if (members.size() < target) continue;
            LocalDateTime expiresAt = members.stream().map(MatchingEntity::deadline).min(LocalDateTime::compareTo)
                    .orElse(seed.expiresAt());
            result.add(new CandidateProposal(List.copyOf(members), seed.start(), seed.end(), seed.score(),
                    seed.timeScore(), expiresAt, name()));
            if (result.size() >= limit) break;
        }
        return result;
    }

    private PairScore pair(MatchingEntity left, MatchingEntity right) {
        if (left.ownerId().equals(right.ownerId())) return null;
        if (!left.activityProject().equals(right.activityProject())) return null;
        if (Math.min(left.maximumPeople(), right.maximumPeople()) < 2) return null;
        TimeMatch time = bestTime(left.timeWindows(), right.timeWindows());
        if (time == null || time.gapMinutes() > 120) return null;
        double keyword = jaccard(left.keywords(), right.keywords());
        double score = 0.5 + 0.32 * time.score() + 0.18 * keyword;
        if (score < 0.58) return null;
        LocalDateTime expiresAt = left.deadline().isBefore(right.deadline()) ? left.deadline() : right.deadline();
        return new PairScore(left, right, time.start(), time.end(), score, time.score(), expiresAt);
    }

    private TimeMatch bestTime(List<TimeWindow> left, List<TimeWindow> right) {
        TimeMatch best = null;
        for (TimeWindow first : left) {
            for (TimeWindow second : right) {
                LocalDateTime overlapStart = first.start().isAfter(second.start()) ? first.start() : second.start();
                LocalDateTime overlapEnd = first.end().isBefore(second.end()) ? first.end() : second.end();
                long gap;
                double score;
                LocalDateTime start;
                LocalDateTime end;
                if (overlapEnd.isAfter(overlapStart)) {
                    long overlap = Duration.between(overlapStart, overlapEnd).toMinutes();
                    long shorter = Math.max(1, Math.min(Duration.between(first.start(), first.end()).toMinutes(),
                            Duration.between(second.start(), second.end()).toMinutes()));
                    gap = 0;
                    score = Math.min(1.0, 0.65 + 0.35 * overlap / shorter);
                    start = overlapStart;
                    end = overlapEnd;
                } else {
                    gap = first.end().isBefore(second.start())
                            ? Duration.between(first.end(), second.start()).toMinutes()
                            : Duration.between(second.end(), first.start()).toMinutes();
                    score = Math.max(0.0, 0.6 * (1.0 - gap / 120.0));
                    start = first.start().isBefore(second.start()) ? first.start() : second.start();
                    end = first.end().isAfter(second.end()) ? first.end() : second.end();
                }
                TimeMatch candidate = new TimeMatch(start, end, Math.max(0, gap), score);
                if (best == null || candidate.score() > best.score()) best = candidate;
            }
        }
        return best;
    }

    private double jaccard(List<String> left, List<String> right) {
        Set<String> union = new HashSet<>(left);
        union.addAll(right);
        if (union.isEmpty()) return 0;
        Set<String> intersection = new HashSet<>(left);
        intersection.retainAll(right);
        return (double) intersection.size() / union.size();
    }

    private record TimeMatch(LocalDateTime start, LocalDateTime end, long gapMinutes, double score) { }
    private record PairScore(MatchingEntity left, MatchingEntity right, LocalDateTime start,
            LocalDateTime end, double score, double timeScore, LocalDateTime expiresAt) { }
}
