// The interpunct of names such as 左侧 · 机台 A, drawn with its spacing a little under one character
// wide (maintainer 2026-12-21: “· 加上间距占一个字宽”, 2026-12-22: “可以再缩一个像素”), and never at the start or end of a line: the
// characters on either side stay on its line. The terminal does the same in PanguText.

export const DOT = '·'

/**
 * Splits [text] at each interpunct (with the spaces written around it). Returns plain text parts
 * and runs; a run is the character before a dot, the dot and the character after it, kept on one
 * line. A one-character part between two dots joins both runs.
 */
export function dotParts(text) {
  const value = String(text ?? '')
  const pieces = value.split(/[^\S\n]*·[^\S\n]*/)
  if (pieces.length === 1) return value ? [{ text: value }] : []
  const parts = []
  pieces.forEach((piece, index) => {
    const chars = Array.from(piece)
    if (index === 0) {
      if (chars.length) parts.push({ text: piece })
      return
    }
    const last = parts[parts.length - 1]
    let run
    if (last && last.run) {
      run = last
    } else if (last && last.text) {
      const before = Array.from(last.text)
      // After a line break the dot begins a line of its own (a list in a paragraph).
      const kept = before[before.length - 1] === '\n' ? null : before.pop()
      if (before.length) last.text = before.join('')
      else parts.pop()
      run = { run: kept === null ? [] : [kept] }
      parts.push(run)
    } else {
      run = { run: [] }
      parts.push(run)
    }
    run.run.push(DOT)
    if (chars.length) run.run.push(chars.shift())
    if (chars.length) parts.push({ text: chars.join('') })
  })
  return parts
}
