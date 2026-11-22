package com.unilink.server.entity.chat;
import lombok.Data;
@Data public class ConversationGate {
 private Long id,userLow,userHigh,initiatorId,contextPostId;
 private String requestState,contextTitle,contextSummary;
}
