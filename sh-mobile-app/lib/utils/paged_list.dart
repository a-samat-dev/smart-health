import 'package:flutter/foundation.dart';

import '../models/page.dart';

/// Pages through a list with "Load more". load(page) fetches one page. Also keeps the loaded items in step
/// after an add, edit or delete.
class PagedList<T> extends ChangeNotifier {
  PagedList(this._load, this._idOf) {
    reload();
  }

  final Future<PageOf<T>> Function(int page) _load;
  final String Function(T item) _idOf;

  List<T>? items;
  PageOf<T>? _page;
  Object? error;
  bool loadingMore = false;
  bool _disposed = false;

  int get totalItems => _page?.totalItems ?? 0;

  bool get hasMore => _page?.hasMore ?? false;

  Future<void> reload() async {
    items = null;
    error = null;
    _notify();
    try {
      final loaded = await _load(0);
      items = loaded.items;
      _page = loaded;
    } catch (loadError) {
      error = loadError;
    }
    _notify();
  }

  Future<void> loadMore() async {
    loadingMore = true;
    _notify();
    try {
      final loaded = await _load(_page!.page + 1);
      // Skips items that moved to the next page because new items were added meanwhile.
      final known = items!.map(_idOf).toSet();
      items = [...items!, ...loaded.items.where((item) => !known.contains(_idOf(item)))];
      _page = loaded;
    } catch (loadError) {
      error = loadError;
    }
    loadingMore = false;
    _notify();
  }

  void added(T item) {
    items = [item, ...items!];
    _page = _withTotal(1);
    _notify();
  }

  void changed(T item) {
    items = [for (final other in items!) _idOf(other) == _idOf(item) ? item : other];
    _notify();
  }

  void removed(String id) {
    items = items!.where((item) => _idOf(item) != id).toList();
    _page = _withTotal(-1);
    _notify();
  }

  PageOf<T>? _withTotal(int change) => _page == null
      ? null
      : PageOf(items: _page!.items, page: _page!.page, totalItems: _page!.totalItems + change, totalPages: _page!.totalPages);

  // A load may finish after the screen that owns the list has closed.
  void _notify() {
    if (!_disposed) {
      notifyListeners();
    }
  }

  @override
  void dispose() {
    _disposed = true;
    super.dispose();
  }
}
