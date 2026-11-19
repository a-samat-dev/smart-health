package kz.samat.smarthealth.notificationservice.service;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.HashMap;

import kz.samat.smarthealth.notificationservice.exception.DeviceNotFoundException;
import kz.samat.smarthealth.notificationservice.exception.ForbiddenException;
import kz.samat.smarthealth.notificationservice.model.dto.PushAction;
import kz.samat.smarthealth.notificationservice.model.dto.TestPushResponse;
import kz.samat.smarthealth.notificationservice.model.entity.DeviceToken;
import kz.samat.smarthealth.notificationservice.model.entity.Notification;
import kz.samat.smarthealth.notificationservice.repository.DeviceTokenRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;

/** The patients' phones and the push notifications sent to them. */
@Slf4j
@Service
@RequiredArgsConstructor
public class PushNotificationService {

    static final String PATIENT = "PATIENT";

    static final String TEST_TYPE = "TEST";
    static final String TEST_TITLE = "Smart Health";
    static final String TEST_BODY = "Hello world";

    /** The test notification's buttons: Yes answers POST /test/yes, No only dismisses it. */
    static final List<PushAction> TEST_ACTIONS = List.of(
            PushAction.request("yes", "Yes", "POST", "/notification-service/test/yes"),
            PushAction.dismiss("no", "No"));

    /** Android shows at most three buttons on a notification. */
    static final int MAX_ACTIONS = 3;

    private final DeviceTokenRepository deviceTokenRepository;
    private final PushSender pushSender;
    private final JsonMapper jsonMapper;

    /** Remembers the patient's phone, taking the token over from whoever used the phone before. */
    @Transactional
    public void registerDevice(UUID userId, List<String> roles, String token) {
        if (!roles.contains(PATIENT)) {
            throw new ForbiddenException("Only patients can receive push notifications");
        }
        DeviceToken device = deviceTokenRepository.findById(token).orElseGet(DeviceToken::new);
        device.setToken(token);
        device.setUserId(userId);
        device.setPlatform(DeviceToken.ANDROID);
        deviceTokenRepository.save(device);
    }

    /** Forgets the phone, as when the patient signs out on it. Someone else's token is left alone. */
    @Transactional
    public void unregisterDevice(UUID userId, String token) {
        deviceTokenRepository.findById(token)
                .filter(device -> device.getUserId().equals(userId))
                .ifPresent(deviceTokenRepository::delete);
    }

    /** Sends the test notification to each of the patient's phones, forgetting those Firebase no longer knows. */
    // A 404 for phones that are all gone must still forget them.
    @Transactional(noRollbackFor = DeviceNotFoundException.class)
    public TestPushResponse sendTest(UUID userId) {
        return sendPush(userId, TEST_TYPE, TEST_TITLE, TEST_BODY, TEST_ACTIONS);
    }

    /** Called inside the scheduled delivery's transaction; consent buttons reuse the app's push actions. */
    public void sendNotification(Notification notification) {
        List<PushAction> actions = NotificationService.MEDICAL_RECORD_SAVED.equals(notification.getType())
                ? List.of(PushAction.request("yes", "Yes", "POST",
                        "/medical-record-service/api/v1/appointments/"
                                + notification.getLink().substring("/visits/".length()) + "/medical-record/analysis"),
                        PushAction.dismiss("no", "No"))
                : List.of();
        sendPush(notification.getUserId(), notification.getType(), notification.getTitle(), notification.getMessage(),
                actions, notification.getLink());
    }

    /**
     * Sends a push to each of the user's phones, with up to three buttons, and forgets the phones Firebase no
     * longer knows. Throws DeviceNotFoundException when no phone got it.
     */
    private TestPushResponse sendPush(UUID userId, String type, String title, String body, List<PushAction> actions) {
        return sendPush(userId, type, title, body, actions, null);
    }

    private TestPushResponse sendPush(UUID userId, String type, String title, String body, List<PushAction> actions, String link) {
        if (actions.size() > MAX_ACTIONS) {
            throw new IllegalArgumentException("A push notification has at most " + MAX_ACTIONS + " buttons");
        }
        List<DeviceToken> devices = deviceTokenRepository.findByUserId(userId);
        // The app shows a push only to the user it names, in case the phone still has someone else's token,
        // as after signing out offline. Data values must be strings, so the buttons go as JSON.
        Map<String, String> data = new HashMap<>(Map.of("type", type, "title", title, "body", body, "userId", userId.toString(),
                "actions", jsonMapper.writeValueAsString(actions)));
        if (link != null) data.put("link", link);
        int sent = 0;
        for (DeviceToken device : devices) {
            if (pushSender.send(device.getToken(), data)) {
                sent++;
            } else {
                deviceTokenRepository.delete(device);
            }
        }
        if (sent == 0) {
            throw new DeviceNotFoundException(userId);
        }
        return new TestPushResponse(userId, sent);
    }

    /** The patient tapped Yes on the test notification. */
    public void acceptTest(UUID userId) {
        log.info("User {} answered Yes to the test push notification", userId);
    }
}
