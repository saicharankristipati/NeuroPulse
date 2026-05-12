package com.lastmile.service;

import com.twilio.rest.api.v2010.account.Message;
import com.twilio.type.PhoneNumber;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

@Service
public class TwilioService {

    private static final Logger log = LoggerFactory.getLogger(TwilioService.class);

    private final String fromNumber;
    private final String accountSid;

    public TwilioService(@Value("${twilio.whatsapp.from}") String fromNumber,
                         @Value("${twilio.account.sid}") String accountSid) {
        this.fromNumber = fromNumber;
        this.accountSid = accountSid;
    }

    /**
     * Send a WhatsApp message via Twilio.
     * Returns the Twilio message SID, or null if Twilio is not configured.
     * Expects 'to' in the form "whatsapp:+15551234567" — matches what Twilio's webhook sends.
     */
    public String sendWhatsApp(String to, String body) {
        if (accountSid == null || accountSid.isBlank()) {
            log.warn("Twilio not configured; skipping send to {}: {}", to, body);
            return null;
        }
        try {
            Message message = Message.creator(
                    new PhoneNumber(to),
                    new PhoneNumber(fromNumber),
                    body
            ).create();
            log.info("Sent WhatsApp to {} (SID {})", to, message.getSid());
            return message.getSid();
        } catch (Exception e) {
            log.error("Failed to send WhatsApp to {}: {}", to, e.getMessage(), e);
            return null;
        }
    }
}
