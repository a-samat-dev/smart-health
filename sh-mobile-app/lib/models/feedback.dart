/// What a patient wrote about a doctor.
class DoctorFeedbackItem {
  const DoctorFeedbackItem({
    required this.id,
    required this.authorId,
    required this.authorName,
    required this.doctorId,
    required this.doctorName,
    required this.text,
    required this.createdAt,
    required this.updatedAt,
  });

  factory DoctorFeedbackItem.fromJson(Map<String, dynamic> json) => DoctorFeedbackItem(
        id: json['id'] as String,
        authorId: json['authorId'] as String,
        authorName: json['authorName'] as String,
        doctorId: json['doctorId'] as String,
        doctorName: json['doctorName'] as String,
        text: json['text'] as String,
        createdAt: DateTime.parse(json['createdAt'] as String).toLocal(),
        updatedAt: DateTime.parse(json['updatedAt'] as String).toLocal(),
      );

  final String id;
  final String authorId;
  final String authorName;
  final String doctorId;
  final String doctorName;
  final String text;
  final DateTime createdAt;
  final DateTime updatedAt;

  /// Saving sets updatedAt a moment after createdAt, so only a later change counts as an edit.
  bool get wasEdited => updatedAt.difference(createdAt) > const Duration(seconds: 1);
}
