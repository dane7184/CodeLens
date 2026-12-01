function sumScores(scores) {
  let total = 0;
  for (let i = 0; i <= scores.length; i++) {
    total += scores[i];
  }
  return total;
}

module.exports = { sumScores };
