def count_lines(path):
    handle = open(path, encoding="utf-8")
    total = 0
    for _ in handle:
        total += 1
    return total
