package controller;

import util.MessageUtil;
import java.io.IOException;
import java.io.BufferedReader;
import java.util.*;
import javax.servlet.*;
import javax.servlet.annotation.WebServlet;
import javax.servlet.http.*;
import com.google.gson.Gson;
import com.google.gson.JsonObject;
import com.google.gson.JsonElement;

@WebServlet("/MessagesServlet")
public class MessagesServlet extends HttpServlet {
    
    private Gson gson = new Gson();
    
    protected void doGet(HttpServletRequest request, HttpServletResponse response)
            throws ServletException, IOException {
        
        response.setContentType("application/json");
        response.setCharacterEncoding("UTF-8");
        
        HttpSession session = request.getSession(false);
        
        if (session == null || session.getAttribute("user_id") == null) {
            response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
            response.getWriter().write("{\"error\": \"Not authenticated\"}");
            System.out.println("ERROR: Session validation failed");
            return;
        }
        
        Integer userId = (Integer) session.getAttribute("user_id");
        String action = request.getParameter("action");
        
        System.out.println("=== MessagesServlet GET Started ===");
        System.out.println("Action: " + action + ", User ID: " + userId);
        
        if ("getConversations".equals(action)) {
            try {
                List<Map<String, Object>> conversations = MessageUtil.getConversations(userId);
                response.setStatus(HttpServletResponse.SC_OK);
                response.getWriter().write(gson.toJson(conversations));
                System.out.println("SUCCESS: Returned " + conversations.size() + " conversations");
            } catch (Exception e) {
                System.err.println("ERROR in getConversations: " + e.getMessage());
                e.printStackTrace();
                response.setStatus(HttpServletResponse.SC_INTERNAL_SERVER_ERROR);
                response.getWriter().write("{\"error\": \"" + e.getMessage() + "\"}");
            }
            
        } else if ("getChatHistory".equals(action)) {
            String otherUserIdStr = request.getParameter("otherUserId");
            
            if (otherUserIdStr == null || otherUserIdStr.isEmpty()) {
                response.setStatus(HttpServletResponse.SC_BAD_REQUEST);
                response.getWriter().write("{\"error\": \"otherUserId required\"}");
                return;
            }
            
            try {
                int otherUserId = Integer.parseInt(otherUserIdStr);
                List<Map<String, Object>> messages = MessageUtil.getMessageHistory(userId, otherUserId);
                response.setStatus(HttpServletResponse.SC_OK);
                response.getWriter().write(gson.toJson(messages));
                System.out.println("SUCCESS: Returned " + messages.size() + " messages");
            } catch (NumberFormatException e) {
                response.setStatus(HttpServletResponse.SC_BAD_REQUEST);
                response.getWriter().write("{\"error\": \"Invalid otherUserId\"}");
            } catch (Exception e) {
                System.err.println("ERROR in getChatHistory: " + e.getMessage());
                e.printStackTrace();
                response.setStatus(HttpServletResponse.SC_INTERNAL_SERVER_ERROR);
                response.getWriter().write("{\"error\": \"" + e.getMessage() + "\"}");
            }
        } else {
            response.setStatus(HttpServletResponse.SC_BAD_REQUEST);
            response.getWriter().write("{\"error\": \"Unknown action\"}");
        }
        
        System.out.println("=== MessagesServlet GET Ended ===");
    }
    
    protected void doPost(HttpServletRequest request, HttpServletResponse response)
            throws ServletException, IOException {
        
        response.setContentType("application/json");
        response.setCharacterEncoding("UTF-8");
        request.setCharacterEncoding("UTF-8");
        
        HttpSession session = request.getSession(false);
        
        System.out.println("=== MessagesServlet POST Started ===");
        
        if (session == null || session.getAttribute("user_id") == null) {
            response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
            response.getWriter().write("{\"error\": \"Not authenticated\"}");
            System.out.println("ERROR: Session is null or user_id not found");
            return;
        }
        
        Integer userId = (Integer) session.getAttribute("user_id");
        String userEmail = (String) session.getAttribute("email");
        
        System.out.println("DEBUG: userId=" + userId + ", userEmail=" + userEmail);
        
        try {
            // Read JSON from request body
            StringBuilder jsonBuilder = new StringBuilder();
            String line;
            BufferedReader reader = request.getReader();
            while ((line = reader.readLine()) != null) {
                jsonBuilder.append(line);
            }
            
            String jsonBody = jsonBuilder.toString();
            System.out.println("DEBUG: Received JSON body: " + jsonBody);
            
            if (jsonBody.isEmpty()) {
                response.setStatus(HttpServletResponse.SC_BAD_REQUEST);
                response.getWriter().write("{\"error\": \"Empty request body\"}");
                System.out.println("ERROR: Request body is empty");
                return;
            }
            
            JsonObject jsonRequest = gson.fromJson(jsonBody, JsonObject.class);
            
            if (jsonRequest == null) {
                response.setStatus(HttpServletResponse.SC_BAD_REQUEST);
                response.getWriter().write("{\"error\": \"Invalid JSON\"}");
                return;
            }
            
            String action = null;
            if (jsonRequest.has("action")) {
                JsonElement actionElement = jsonRequest.get("action");
                if (!actionElement.isJsonNull()) {
                    action = actionElement.getAsString();
                }
            }
            
            System.out.println("DEBUG: Parsed action: " + action);
            
            if (action == null || action.isEmpty()) {
                response.setStatus(HttpServletResponse.SC_BAD_REQUEST);
                response.getWriter().write("{\"error\": \"action parameter required\"}");
                System.out.println("ERROR: action is null or empty");
                return;
            }
            
            if ("sendMessage".equals(action)) {
                handleSendMessage(jsonRequest, response, userId);
            } else if ("startNewChat".equals(action)) {
                handleStartNewChat(jsonRequest, response, userId, userEmail);
            } else {
                response.setStatus(HttpServletResponse.SC_BAD_REQUEST);
                response.getWriter().write("{\"error\": \"Unknown action: " + action + "\"}");
                System.out.println("ERROR: Unknown action: " + action);
            }
            
        } catch (com.google.gson.JsonSyntaxException e) {
            System.err.println("ERROR: Invalid JSON format: " + e.getMessage());
            e.printStackTrace();
            response.setStatus(HttpServletResponse.SC_BAD_REQUEST);
            response.getWriter().write("{\"error\": \"Invalid JSON format: " + e.getMessage() + "\"}");
        } catch (Exception e) {
            System.err.println("ERROR in MessagesServlet POST: " + e.getMessage());
            e.printStackTrace();
            response.setStatus(HttpServletResponse.SC_INTERNAL_SERVER_ERROR);
            response.getWriter().write("{\"error\": \"Internal server error: " + e.getMessage() + "\"}");
        }
        
        System.out.println("=== MessagesServlet POST Ended ===");
    }
    
    private void handleSendMessage(JsonObject json, HttpServletResponse response, Integer userId) throws IOException {
        try {
            if (!json.has("recipientId") || !json.has("messageText")) {
                response.setStatus(HttpServletResponse.SC_BAD_REQUEST);
                response.getWriter().write("{\"error\": \"Missing recipientId or messageText\"}");
                return;
            }
            
            int recipientId = json.get("recipientId").getAsInt();
            String messageText = json.get("messageText").getAsString().trim();
            
            System.out.println("DEBUG: sendMessage - recipientId: " + recipientId + ", messageText length: " + messageText.length());
            
            if (messageText.isEmpty()) {
                response.setStatus(HttpServletResponse.SC_BAD_REQUEST);
                response.getWriter().write("{\"error\": \"Message cannot be empty\"}");
                return;
            }
            
            if (recipientId == userId) {
                response.setStatus(HttpServletResponse.SC_BAD_REQUEST);
                response.getWriter().write("{\"error\": \"You cannot message yourself\"}");
                return;
            }
            
            MessageUtil.createOrGetConversation(userId, recipientId);
            boolean saved = MessageUtil.saveMessage(userId, recipientId, messageText);
            
            if (saved) {
                MessageUtil.updateConversationTimestamp(userId, recipientId);
                response.setStatus(HttpServletResponse.SC_OK);
                response.getWriter().write("{\"status\": \"success\"}");
                System.out.println("SUCCESS: Message sent");
            } else {
                response.setStatus(HttpServletResponse.SC_INTERNAL_SERVER_ERROR);
                response.getWriter().write("{\"error\": \"Failed to save message\"}");
            }
        } catch (Exception e) {
            System.err.println("ERROR in sendMessage: " + e.getMessage());
            e.printStackTrace();
            response.setStatus(HttpServletResponse.SC_INTERNAL_SERVER_ERROR);
            response.getWriter().write("{\"error\": \"" + e.getMessage() + "\"}");
        }
    }
    
    private void handleStartNewChat(JsonObject json, HttpServletResponse response, Integer userId, String userEmail) throws IOException {
        try {
            if (!json.has("recipientEmail")) {
                response.setStatus(HttpServletResponse.SC_BAD_REQUEST);
                response.getWriter().write("{\"error\": \"Missing recipientEmail\"}");
                return;
            }
            
            String recipientEmail = json.get("recipientEmail").getAsString().trim();
            
            System.out.println("DEBUG: startNewChat - recipientEmail: " + recipientEmail + ", userEmail: " + userEmail);
            
            if (recipientEmail.isEmpty()) {
                response.setStatus(HttpServletResponse.SC_BAD_REQUEST);
                response.getWriter().write("{\"error\": \"Email cannot be empty\"}");
                return;
            }
            
            if (recipientEmail.equalsIgnoreCase(userEmail)) {
                response.setStatus(HttpServletResponse.SC_BAD_REQUEST);
                response.getWriter().write("{\"error\": \"You cannot message yourself\"}");
                return;
            }
            
            Map<String, Object> recipient = MessageUtil.getUserByEmail(recipientEmail);
            
            if (recipient == null) {
                response.setStatus(HttpServletResponse.SC_NOT_FOUND);
                response.getWriter().write("{\"status\": \"error\", \"message\": \"Email not found in system\"}");
                System.out.println("ERROR: Email not found: " + recipientEmail);
                return;
            }
            
            int recipientId = (Integer) recipient.get("userId");
            String recipientName = (String) recipient.get("fullName");
            
            System.out.println("DEBUG: Recipient found - ID: " + recipientId + ", Name: " + recipientName);
            
            boolean created = MessageUtil.createOrGetConversation(userId, recipientId);
            
            if (created) {
                response.setStatus(HttpServletResponse.SC_OK);
                response.getWriter().write("{\"status\": \"success\", \"recipientId\": " + recipientId + 
                                          ", \"recipientName\": \"" + escapeJson(recipientName) + "\"}");
                System.out.println("SUCCESS: Chat started with recipient ID: " + recipientId);
            } else {
                response.setStatus(HttpServletResponse.SC_INTERNAL_SERVER_ERROR);
                response.getWriter().write("{\"error\": \"Failed to create conversation\"}");
            }
        } catch (Exception e) {
            System.err.println("ERROR in startNewChat: " + e.getMessage());
            e.printStackTrace();
            response.setStatus(HttpServletResponse.SC_INTERNAL_SERVER_ERROR);
            response.getWriter().write("{\"error\": \"" + e.getMessage() + "\"}");
        }
    }
    
    private String escapeJson(String str) {
        if (str == null) return "";
        return str.replace("\\", "\\\\")
                  .replace("\"", "\\\"")
                  .replace("\n", "\\n")
                  .replace("\r", "\\r")
                  .replace("\t", "\\t");
    }
}