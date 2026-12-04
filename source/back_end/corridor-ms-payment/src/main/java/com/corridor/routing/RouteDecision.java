package com.corridor.routing;

import java.util.List;

public record RouteDecision(String strategy, String channelCode, String channelName,
                            double score, String reason, List<CandidateScore> candidates) {
}
