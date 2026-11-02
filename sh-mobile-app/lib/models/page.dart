/// One page of a list, numbered from 0.
class PageOf<T> {
  const PageOf({required this.items, required this.page, required this.totalItems, required this.totalPages});

  factory PageOf.fromJson(Map<String, dynamic> json, T Function(Map<String, dynamic>) item) => PageOf(
        items: (json['items'] as List<dynamic>).map((value) => item(value as Map<String, dynamic>)).toList(),
        page: json['page'] as int,
        totalItems: (json['totalItems'] as num).toInt(),
        totalPages: json['totalPages'] as int,
      );

  final List<T> items;
  final int page;
  final int totalItems;
  final int totalPages;

  bool get hasMore => page + 1 < totalPages;
}
