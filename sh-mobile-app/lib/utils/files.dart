import 'package:file_picker/file_picker.dart';
import 'package:image_picker/image_picker.dart';

import '../api/api_client.dart';
import '../i18n/language.dart';

const _contentTypes = {
  'pdf': 'application/pdf',
  'jpg': 'image/jpeg',
  'jpeg': 'image/jpeg',
  'png': 'image/png',
  'webp': 'image/webp',
};

/// The size the services accept for documents and licenses.
const maxFileBytes = 10 * 1024 * 1024;

/// Thrown when the chosen file is not one of the allowed kinds or is too large.
class FileChoiceError implements Exception {
  const FileChoiceError(this.message);

  final String message;

  @override
  String toString() => message;
}

/// Lets the user choose one file with one of the extensions, at most maxBytes, and returns it as the multipart
/// part field; null when they cancel.
Future<FilePart?> pickFile({required String field, required List<String> extensions, required int maxBytes}) async {
  final file = await FilePicker.pickFile(type: FileType.custom, allowedExtensions: extensions);
  if (file == null) {
    return null;
  }
  final extension = file.extension?.toLowerCase();
  if (extension == null || !extensions.contains(extension)) {
    throw FileChoiceError(t('Choose a {types} file.', {'types': _describe(extensions)}));
  }
  final bytes = await file.readAsBytes();
  // The services check too; this gives a clear message before a long upload.
  if (bytes.length > maxBytes) {
    throw FileChoiceError(t('The file must be at most {size} MB.', {'size': maxBytes ~/ (1024 * 1024)}));
  }
  return FilePart(field, file.name, bytes, _contentTypes[extension]!);
}

/// Lets the user choose a photo, or take one when source is the camera, and returns it as the multipart part
/// field: a JPEG, PNG or WebP of at most maxBytes; null when they cancel. Photos larger than maxDimension on a side
/// are scaled down first, so a phone camera's picture fits.
Future<FilePart?> pickImage({
  required String field,
  required ImageSource source,
  required int maxBytes,
  double maxDimension = 1024,
}) async {
  final image =
      await ImagePicker().pickImage(source: source, maxWidth: maxDimension, maxHeight: maxDimension, imageQuality: 90);
  if (image == null) {
    return null;
  }
  final extension = image.name.split('.').last.toLowerCase();
  final contentType = _contentTypes[extension];
  // Such as a HEIC or GIF photo, which the services do not take.
  if (contentType == null || !contentType.startsWith('image/')) {
    throw FileChoiceError(t('Choose a JPEG, PNG or WebP picture.'));
  }
  final bytes = await image.readAsBytes();
  if (bytes.length > maxBytes) {
    throw FileChoiceError(t('The picture must be at most {size} MB.', {'size': maxBytes ~/ (1024 * 1024)}));
  }
  return FilePart(field, image.name, bytes, contentType);
}

String _describe(List<String> extensions) {
  final names = extensions.where((e) => e != 'jpg').map((e) => e.toUpperCase()).toList();
  return names.length == 1 ? names.first : t('{first} or {last}', {'first': names.sublist(0, names.length - 1).join(', '), 'last': names.last});
}

/// Such as "7 KB" or "1.4 MB".
String formatFileSize(int bytes) =>
    bytes < 1024 * 1024
        ? t('{size} KB', {'size': (bytes / 1024).ceil()})
        : t('{size} MB', {'size': (bytes / 1024 / 1024).toStringAsFixed(1)});
