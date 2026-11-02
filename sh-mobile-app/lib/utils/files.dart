import 'package:file_picker/file_picker.dart';

import '../api/api_client.dart';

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
    throw FileChoiceError('Choose a ${_describe(extensions)} file.');
  }
  final bytes = await file.readAsBytes();
  // The services check too; this gives a clear message before a long upload.
  if (bytes.length > maxBytes) {
    throw FileChoiceError('The file must be at most ${maxBytes ~/ (1024 * 1024)} MB.');
  }
  return FilePart(field, file.name, bytes, _contentTypes[extension]!);
}

String _describe(List<String> extensions) {
  final names = extensions.where((e) => e != 'jpg').map((e) => e.toUpperCase()).toList();
  return names.length == 1 ? names.first : '${names.sublist(0, names.length - 1).join(', ')} or ${names.last}';
}

/// Such as "7 KB" or "1.4 MB".
String formatFileSize(int bytes) =>
    bytes < 1024 * 1024 ? '${(bytes / 1024).ceil()} KB' : '${(bytes / 1024 / 1024).toStringAsFixed(1)} MB';
