import { useReducer } from "react"

// Binary insertion, one question at a time: where does a new film go in a list that is already in
// order? The answer is an index in [lo, hi]. Each "which did you like more?" is asked against the
// film in the middle of that range, and either answer rules out half of it:
//
//   liked the new one more  -> it belongs above the middle film:  hi = mid
//   liked the old one more  -> it belongs below it:               lo = mid + 1
//
// When lo meets hi there is only one place left, and that is the answer. A tier of n films takes
// at most ceil(log2(n + 1)) questions: 3 for 7 films, 7 for 100. Asking film by film would be up
// to n, which is the "don't make me rank against every single movie" the design rules out.
//
// It is a reducer over a small state (two numbers and an undo stack), not a hook full of
// setStates, because each answer is one atomic step that also records how to take it back.

export interface RankState {
  lo: number
  hi: number
  // Ranges before each answer, so Undo walks back one question at a time.
  history: { lo: number; hi: number }[]
}

export type RankAction = { type: "prefer"; newFilm: boolean } | { type: "too-close" } | { type: "undo" }

export function initialRank(size: number): RankState {
  return { lo: 0, hi: size, history: [] }
}

export function middle(state: RankState): number {
  return Math.floor((state.lo + state.hi) / 2)
}

export function rankReducer(state: RankState, action: RankAction): RankState {
  if (action.type === "undo") {
    const previous = state.history.at(-1)
    return previous ? { ...previous, history: state.history.slice(0, -1) } : state
  }
  if (state.lo >= state.hi) return state

  const mid = middle(state)
  const history = [...state.history, { lo: state.lo, hi: state.hi }]
  // "Too close to call" settles it right here: just above the film it was being compared with.
  // Beli offers the same escape hatch; it beats forcing a coin-flip answer.
  if (action.type === "too-close") return { lo: mid, hi: mid, history }
  return action.newFilm ? { lo: state.lo, hi: mid, history } : { lo: mid + 1, hi: state.hi, history }
}

// The most questions still possible: a range of k candidate places needs ceil(log2(k)) more.
export function questionsLeft(state: RankState): number {
  const places = state.hi - state.lo + 1
  return places <= 1 ? 0 : Math.ceil(Math.log2(places))
}

// onPlaced fires from the answer's own click handler, the moment the range closes: the next state
// is computed with the same pure reducer before dispatching, so there's no effect watching for
// "done" and no extra render in between.
export function useBinaryRank(size: number, onPlaced: (position: number) => void) {
  const [state, dispatch] = useReducer(rankReducer, size, initialRank)
  const act = (action: RankAction) => {
    const next = rankReducer(state, action)
    dispatch(action)
    if (action.type !== "undo" && next.lo >= next.hi) onPlaced(next.lo)
  }
  return {
    state,
    done: state.lo >= state.hi,
    // Index of the film being compared against; meaningful only while not done.
    opponentIndex: middle(state),
    asked: state.history.length,
    questionsLeft: questionsLeft(state),
    canUndo: state.history.length > 0,
    preferNew: () => act({ type: "prefer", newFilm: true }),
    preferOld: () => act({ type: "prefer", newFilm: false }),
    tooClose: () => act({ type: "too-close" }),
    undo: () => act({ type: "undo" }),
  }
}

export type BinaryRank = ReturnType<typeof useBinaryRank>
