/// A failed request, with the status and the message from the ApiError body the services return. Status 0
/// means the server could not be reached.
class ApiError implements Exception {
  const ApiError(this.status, this.message, [this.details = const []]);

  final int status;
  final String message;
  final List<String> details;

  @override
  String toString() => message;
}
