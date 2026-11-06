/// A user's rating of a doctor or a clinic, from 0 to 5 stars, with an optional review.
class DoctorFeedbackItem {
  const DoctorFeedbackItem({
    required this.id,
    required this.authorId,
    required this.authorName,
    required this.doctorId,
    required this.doctorName,
    required this.clinicId,
    required this.clinicName,
    required this.text,
    required this.rating,
    required this.createdAt,
    required this.updatedAt,
  });

  factory DoctorFeedbackItem.fromJson(Map<String, dynamic> json) => DoctorFeedbackItem(
        id: json['id'] as String,
        authorId: json['authorId'] as String,
        authorName: json['authorName'] as String,
        doctorId: json['doctorId'] as String?,
        doctorName: json['doctorName'] as String?,
        clinicId: json['clinicId'] as String?,
        clinicName: json['clinicName'] as String?,
        text: json['text'] as String?,
        rating: json['rating'] as int?,
        createdAt: DateTime.parse(json['createdAt'] as String).toLocal(),
        updatedAt: DateTime.parse(json['updatedAt'] as String).toLocal(),
      );

  final String id;
  final String authorId;
  final String authorName;

  /// Set when the review is about a doctor; then clinicId is null.
  final String? doctorId;
  final String? doctorName;

  /// Set when the review is about a clinic.
  final String? clinicId;
  final String? clinicName;

  /// Null when the author left only stars.
  final String? text;

  /// From 0 to 5; null on feedback written before ratings existed.
  final int? rating;
  final DateTime createdAt;
  final DateTime updatedAt;

  bool get isAboutClinic => clinicId != null;

  /// Saving sets updatedAt a moment after createdAt, so only a later change counts as an edit.
  bool get wasEdited => updatedAt.difference(createdAt) > const Duration(seconds: 1);
}

/// An average rating from 0 to 5 over count ratings; average is null while nobody has rated.
class Rating {
  const Rating(this.average, this.count);

  factory Rating.fromJson(Map<String, dynamic> json) =>
      Rating((json['average'] as num?)?.toDouble(), (json['count'] as num).toInt());

  final double? average;
  final int count;
}
