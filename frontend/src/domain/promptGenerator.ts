export interface PracticePromptOptions {
  courseCode: string
  courseName: string
  section: string
  topics: string
  difficulty: 'easy' | 'medium' | 'hard'
  figCount: number
  mcCount: number
  tfCount: number
  suggestedMinutes: number
  includeLatex: boolean
  includeMermaid: boolean
  allowOpenBook: boolean
}

const DIFF_LABEL: Record<'easy' | 'medium' | 'hard', string> = {
  easy: 'Easy (core concepts)',
  medium: 'Medium (analysis & application)',
  hard: 'Hard (exam-level / deep problem-solving)',
}

export function buildPracticeAiPrompt(opts: PracticePromptOptions): string {
  const total = opts.figCount + opts.mcCount + opts.tfCount
  const topicText = opts.topics.trim() || 'Core course topics'
  const slugHint = `${opts.courseCode.toLowerCase()}-${opts.section}-new-package`

  return `Create 1 ${opts.section.toUpperCase()} practice package for **${opts.courseCode} (${opts.courseName})** as **1 pure JSON object** (no prose outside the JSON code block).

### Package Specification
- Topics: ${topicText}
- Difficulty: ${DIFF_LABEL[opts.difficulty]} (\`"difficulty": "${opts.difficulty}"\`)
- Suggested duration: ${opts.suggestedMinutes} minutes
- Composition (${total} questions):
  - ${opts.figCount} \`"fill_in_group"\` questions (multi-blank calculation / short answer)
  - ${opts.mcCount} \`"multiple_choice"\` questions (mix of single-answer and multi-select where appropriate)
  - ${opts.tfCount} \`"true_false"\` questions (at least 1 keyed \`false\` with a clear \`referenceReason\`)
- LaTeX math notation (\`$...$\` inline, \`$$...$$\` display): ${opts.includeLatex ? 'Yes' : 'Only when needed'}
- Mermaid diagrams (\`flowchart\` / \`sequenceDiagram\`): ${opts.includeMermaid ? 'Yes (at least 1 question using media kind: "mermaid")' : 'Optional'}
- Open Book mode (\`allowOpenBook\` + \`cheatSheet\`): ${opts.allowOpenBook ? 'Yes, include a Markdown+LaTeX formula summary in "cheatSheet"' : 'No'}

### Strict JSON Schema Rules (MUST FOLLOW)
1. **NEVER** place \`{{blank_id}}\` tokens inside LaTeX delimiters \`$...$\` or \`$$...$$\`. CORRECT: \`$z^{(1)}_1$ = {{z1}}\`. WRONG: \`$z^{(1)}_1 = {{z1}}$\`.
2. Every \`{{id}}\` token in \`template\` must match an entry in \`blanks\`, and vice versa.
3. For \`"radio"\` or \`"select"\` blanks, provide at least 2 \`options\` (\`{ "id", "label" }\`) and ensure \`answer\` matches one of \`options[].id\`.
4. For \`"number"\` blanks, \`answer\` must be a plain number (no units); put units in the \`"unit"\` field and do not repeat the unit in \`template\`.
5. Every \`"true_false"\` question must have a non-empty \`"referenceReason"\`.
6. Include \`"explanation"\` and (for worked calculations) \`"workedSteps": string[]\`.

### Target JSON Format
\`\`\`json
{
  "id": "${slugHint}",
  "course": "${opts.courseCode}",
  "section": "${opts.section}",
  "title": "${opts.section.toUpperCase()} ${opts.courseCode} — <Package Title>",
  "description": "<Short 1–2 sentence summary>",
  "suggestedMinutes": ${opts.suggestedMinutes},
  "topics": ["<Topic 1>", "<Topic 2>"],
  "difficulty": "${opts.difficulty}",
  "allowOpenBook": ${opts.allowOpenBook},
  ${opts.allowOpenBook ? '"cheatSheet": "### Key Formulas\\n- ...",\n  ' : ''}"questions": [
    {
      "id": "q1",
      "type": "fill_in_group",
      "points": 25,
      "topic": "<Topic>",
      "difficulty": "${opts.difficulty}",
      "stem": "<Problem scenario / dataset using Markdown & LaTeX>",
      "template": "#### Part A\\n- Value of $x$ = {{x_val}}\\n- Best method: {{method}}",
      "blanks": [
        { "id": "x_val", "inputType": "number", "answer": 0.75, "decimals": 3, "tolerance": 0.002, "unit": "ms", "weight": 1 },
        {
          "id": "method",
          "inputType": "radio",
          "answer": "opt1",
          "options": [
            { "id": "opt1", "label": "Option A" },
            { "id": "opt2", "label": "Option B" }
          ],
          "weight": 1
        }
      ],
      "explanation": "<Concise explanation>",
      "workedSteps": ["Step 1...", "Step 2..."]
    },
    {
      "id": "q2",
      "type": "multiple_choice",
      "points": 15,
      "topic": "<Topic>",
      "difficulty": "medium",
      "stem": "<Multiple-choice question stem>",
      "options": [
        { "id": "a", "text": "<Option A>" },
        { "id": "b", "text": "<Option B>" },
        { "id": "c", "text": "<Option C>" },
        { "id": "d", "text": "<Option D>" }
      ],
      "correctOptionIds": ["b"],
      "explanation": "<Explanation>"
    },
    {
      "id": "q3",
      "type": "true_false",
      "points": 10,
      "topic": "<Topic>",
      "difficulty": "medium",
      "stem": "<True/False statement>",
      "correctAnswer": false,
      "referenceReason": "False. <Clear justification>",
      "explanation": "<Additional explanation>"
    }
  ]
}
\`\`\``
}
