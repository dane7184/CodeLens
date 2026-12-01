def count_lines(path):
    with open(path, encoding="utf-8") as handle:
        total = 0
        for _ in handle:
            total += 1
        return total
