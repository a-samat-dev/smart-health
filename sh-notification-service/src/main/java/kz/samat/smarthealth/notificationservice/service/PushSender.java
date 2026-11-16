package kz.samat.smarthealth.notificationservice.service;

import java.util.Map;

import com.google.firebase.messaging.AndroidConfig;
import com.google.firebase.messaging.FirebaseMessaging;
import com.google.firebase.messaging.FirebaseMessagingException;
import com.google.firebase.messaging.Message;
import com.google.firebase.messaging.MessagingErrorCode;
import kz.samat.smarthealth.notificationservice.exception.PushNotConfiguredException;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Component;

/**
 * Sends push notifications through Firebase Cloud Messaging. They are data-only messages, which the app turns
 * into a notification itself, because only then can it have buttons. The Firebase SDK retries failed sends
 * with backoff on its own.
 */
@Component
@RequiredArgsConstructor
public class PushSender {

    private final ObjectProvider<FirebaseMessaging> firebaseMessaging;

    /** Sends the data to one phone; false when Firebase no longer knows the token, as after the app was removed. */
    public boolean send(String token, Map<String, String> data) {
        FirebaseMessaging messaging = firebaseMessaging.getIfAvailable();
        if (messaging == null) {
            throw new PushNotConfiguredException();
        }
        Message message = Message.builder()
                .setToken(token)
                .putAllData(data)
                // Wakes the phone, so the app can show the notification while in the background.
                .setAndroidConfig(AndroidConfig.builder().setPriority(AndroidConfig.Priority.HIGH).build())
                .build();
        try {
            messaging.send(message);
            return true;
        } catch (FirebaseMessagingException ex) {
            if (ex.getMessagingErrorCode() == MessagingErrorCode.UNREGISTERED
                    || ex.getMessagingErrorCode() == MessagingErrorCode.INVALID_ARGUMENT) {
                return false;
            }
            throw new IllegalStateException("Firebase could not send the push notification", ex);
        }
    }
}
