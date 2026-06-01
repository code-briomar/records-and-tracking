package com.courttrack.sync;

import com.courttrack.dao.CaseInvoiceDao;
import com.courttrack.model.CaseInvoice;
import com.courttrack.ui.Toast;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;
import com.sun.net.httpserver.HttpServer;
import javafx.application.Platform;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.logging.Logger;

public class PaymentReconciliationService {
    private static final Logger LOGGER = Logger.getLogger(PaymentReconciliationService.class.getName());
    private static PaymentReconciliationService instance;
    private HttpServer server;
    private final CaseInvoiceDao invoiceDao = new CaseInvoiceDao();
    private final List<ReconciliationListener> listeners = new ArrayList<>();
    private final Random random = new Random();

    public interface ReconciliationListener {
        void onReconciled(CaseInvoice invoice);
    }

    private PaymentReconciliationService() {
        startWebhookServer();
    }

    public static synchronized PaymentReconciliationService getInstance() {
        if (instance == null) {
            instance = new PaymentReconciliationService();
        }
        return instance;
    }

    public void addListener(ReconciliationListener listener) {
        synchronized (listeners) {
            listeners.add(listener);
        }
    }

    public void removeListener(ReconciliationListener listener) {
        synchronized (listeners) {
            listeners.remove(listener);
        }
    }

    private void notifyListeners(CaseInvoice invoice) {
        synchronized (listeners) {
            for (ReconciliationListener listener : listeners) {
                listener.onReconciled(invoice);
            }
        }
    }

    private void startWebhookServer() {
        try {
            server = HttpServer.create(new InetSocketAddress(9090), 0);
            server.createContext("/api/mpesa/callback", new MpesaCallbackHandler());
            server.setExecutor(null); // default executor
            server.start();
            LOGGER.info("[INFO] M-Pesa Webhook Callback Server started on port 9090 at /api/mpesa/callback");
        } catch (IOException e) {
            LOGGER.warning("[WARN] Failed to start M-Pesa Callback Server (port 9090 may be in use): " + e.getMessage());
        }
    }

    public void stopServer() {
        if (server != null) {
            server.stop(0);
        }
    }

    private class MpesaCallbackHandler implements HttpHandler {
        @Override
        public void handle(HttpExchange exchange) throws IOException {
            if (!"POST".equalsIgnoreCase(exchange.getRequestMethod())) {
                exchange.sendResponseHeaders(405, -1); // Method Not Allowed
                return;
            }

            StringBuilder body = new StringBuilder();
            try (BufferedReader reader = new BufferedReader(new InputStreamReader(exchange.getRequestBody(), StandardCharsets.UTF_8))) {
                String line;
                while ((line = reader.readLine()) != null) {
                    body.append(line);
                }
            }

            String jsonPayload = body.toString();
            LOGGER.info("[INFO] Received M-Pesa callback payload: " + jsonPayload);

            try {
                boolean success = processCallbackPayload(jsonPayload);
                String response = success ? "{\"ResultCode\":0,\"ResultDesc\":\"Accepted\"}" : "{\"ResultCode\":1,\"ResultDesc\":\"Rejected\"}";
                exchange.getResponseHeaders().set("Content-Type", "application/json");
                byte[] bytes = response.getBytes(StandardCharsets.UTF_8);
                exchange.sendResponseHeaders(200, bytes.length);
                try (OutputStream os = exchange.getResponseBody()) {
                    os.write(bytes);
                }
            } catch (Exception e) {
                LOGGER.severe("[ERROR] Failed to process callback payload: " + e.getMessage());
                String response = "{\"ResultCode\":999,\"ResultDesc\":\"Internal Error\"}";
                exchange.getResponseHeaders().set("Content-Type", "application/json");
                byte[] bytes = response.getBytes(StandardCharsets.UTF_8);
                exchange.sendResponseHeaders(500, bytes.length);
                try (OutputStream os = exchange.getResponseBody()) {
                    os.write(bytes);
                }
            }
        }
    }

    public synchronized boolean processCallbackPayload(String jsonPayload) {
        JsonObject root = JsonParser.parseString(jsonPayload).getAsJsonObject();
        if (!root.has("Body")) return false;

        JsonObject bodyObj = root.getAsJsonObject("Body");
        if (!bodyObj.has("stkCallback")) return false;

        JsonObject callbackObj = bodyObj.getAsJsonObject("stkCallback");
        String checkoutRequestId = callbackObj.get("CheckoutRequestID").getAsString();
        int resultCode = callbackObj.get("ResultCode").getAsInt();

        if (resultCode != 0) {
            LOGGER.warning("[WARN] STK Push failed callback received. CheckoutRequestID: " + checkoutRequestId + ", Code: " + resultCode);
            return true; // We successfully parsed the callback, even though it was a failed payment
        }

        JsonObject metadata = callbackObj.getAsJsonObject("CallbackMetadata");
        JsonArray items = metadata.getAsJsonArray("Item");

        String mpesaReceiptNumber = null;
        for (JsonElement element : items) {
            JsonObject item = element.getAsJsonObject();
            String name = item.get("Name").getAsString();
            if ("MpesaReceiptNumber".equals(name)) {
                mpesaReceiptNumber = item.get("Value").getAsString();
                break;
            }
        }

        if (mpesaReceiptNumber == null) {
            mpesaReceiptNumber = "MOCK" + (100000 + random.nextInt(900000));
        }

        final String finalReceipt = mpesaReceiptNumber;
        CaseInvoice invoice = invoiceDao.findByCheckoutId(checkoutRequestId);
        if (invoice != null && "Unpaid".equalsIgnoreCase(invoice.getStatus())) {
            String receiptNum = "JUD-REC-2026-" + (100000 + random.nextInt(900000));
            invoiceDao.markAsPaid(invoice.getInvoiceId(), finalReceipt, receiptNum);

            // Fetch the updated instance to notify UI
            CaseInvoice updated = invoiceDao.findById(invoice.getInvoiceId());
            Platform.runLater(() -> {
                Toast.showSuccess("Payment of KES " + String.format("%,.2f", updated.getAmount()) + 
                                 " received via M-Pesa. Invoice " + updated.getInvoiceNumber() + 
                                 " reconciled!");
                notifyListeners(updated);
            });
            return true;
        } else {
            LOGGER.warning("[WARN] No unpaid matching invoice found for CheckoutRequestID: " + checkoutRequestId);
            return false;
        }
    }

    public void simulateStkPush(CaseInvoice invoice, Runnable onStart, Runnable onComplete) {
        String checkoutId = "ws_CO_" + System.currentTimeMillis() + "_" + (1000 + random.nextInt(9000));
        invoice.setMpesaCheckoutId(checkoutId);
        invoiceDao.update(invoice);

        if (onStart != null) {
            Platform.runLater(onStart);
        }

        // Run simulation in background
        new Thread(() -> {
            try {
                Thread.sleep(3000); // Simulate user receiving STK push on phone, entering PIN, and Safaricom processing
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }

            String mockReceipt = "QEG" + (10000 + random.nextInt(90000)) + "SLK" + (10 + random.nextInt(90));
            String callbackPayload = String.format("""
                {
                  "Body": {
                    "stkCallback": {
                      "MerchantRequestID": "12345-67890-1",
                      "CheckoutRequestID": "%s",
                      "ResultCode": 0,
                      "ResultDesc": "The service request is processed successfully.",
                      "CallbackMetadata": {
                        "Item": [
                          {"Name": "Amount", "Value": %.2f},
                          {"Name": "MpesaReceiptNumber", "Value": "%s"},
                          {"Name": "PhoneNumber", "Value": 254712345678}
                        ]
                      }
                    }
                  }
                }
                """, checkoutId, invoice.getAmount(), mockReceipt);

            // Attempt to HTTP POST to the webhook server to test the actual endpoint
            boolean delivered = false;
            try {
                HttpClient client = HttpClient.newBuilder()
                        .connectTimeout(Duration.ofSeconds(2))
                        .build();
                HttpRequest request = HttpRequest.newBuilder()
                        .uri(URI.create("http://localhost:9090/api/mpesa/callback"))
                        .header("Content-Type", "application/json")
                        .POST(HttpRequest.BodyPublishers.ofString(callbackPayload, StandardCharsets.UTF_8))
                        .build();
                HttpResponse<String> response = client.send(request, HttpResponse.BodyHandlers.ofString());
                if (response.statusCode() == 200) {
                    delivered = true;
                    LOGGER.info("[INFO] STK push callback simulation delivered via HTTP POST!");
                }
            } catch (Exception e) {
                LOGGER.warning("[WARN] HTTP callback delivery failed (server may be offline): " + e.getMessage());
            }

            // Fallback: If HTTP delivery failed (e.g. server binding issues), process payload directly
            if (!delivered) {
                LOGGER.info("[INFO] Delivering STK push callback simulation directly to reconciliation processor.");
                processCallbackPayload(callbackPayload);
            }

            if (onComplete != null) {
                Platform.runLater(onComplete);
            }
        }).start();
    }
}
