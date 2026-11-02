import 'dart:typed_data';

import '../api/api_error.dart';
import '../api/user_api.dart';

// The pictures loaded so far, or null for users without one, so a list of doctors does not fetch the same
// picture again on every visit.
final Map<String, Future<Uint8List?>> _pictures = {};

/// The user's picture, or null when they have none or it cannot be loaded.
Future<Uint8List?> loadProfilePicture(String userId) => _pictures.putIfAbsent(
    userId,
    () => UserApi.getProfilePicture(userId).then<Uint8List?>((bytes) => bytes).catchError((Object error) {
          // Only "no picture" is remembered; anything else is tried again next time.
          if (error is! ApiError || error.status != 404) {
            _pictures.remove(userId);
          }
          return null;
        }));

/// Drops the remembered picture after it changed, so the next load fetches the new one.
void forgetProfilePicture(String userId) => _pictures.remove(userId);
