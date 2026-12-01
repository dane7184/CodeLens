def add_tag(tag, tags=None):
    if tags is None:
        tags = []
    tags.append(tag)
    return tags


def tag_all(items):
    return [add_tag(item) for item in items]
