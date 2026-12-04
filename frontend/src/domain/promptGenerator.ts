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

const DIFF_ID: Record<'easy' | 'medium' | 'hard', string> = {
  easy: 'Mudah (konsep dasar)',
  medium: 'Sedang (analisis & penerapan)',
  hard: 'Sulit (setara UAS / perhitungan mendalam)',
}

export function buildPracticeAiPrompt(opts: PracticePromptOptions): string {
  const total = opts.figCount + opts.mcCount + opts.tfCount
  const topicText = opts.topics.trim() || 'Materi inti mata kuliah'
  const slugHint = `${opts.courseCode.toLowerCase()}-${opts.section}-paket-baru`

  return `Buatkan 1 paket latihan ${opts.section.toUpperCase()} untuk mata kuliah **${opts.courseCode} (${opts.courseName})** dalam **Bahasa Indonesia** sebagai **1 objek JSON murni** (tanpa teks pembuka/penutup di luar blok JSON).

### Spesifikasi Paket
- Topik: ${topicText}
- Tingkat kesulitan: ${DIFF_ID[opts.difficulty]} (\`"difficulty": "${opts.difficulty}"\`)
- Durasi saran: ${opts.suggestedMinutes} menit
- Komposisi ${total} soal:
  - ${opts.figCount} soal \`"fill_in_group"\` (Isian Singkat / Hitungan multi-blank)
  - ${opts.mcCount} soal \`"multiple_choice"\` (campuran jawaban tunggal dan multi-jawaban jika relevan)
  - ${opts.tfCount} soal \`"true_false"\` (minimal 1 berkunci \`false\` dengan \`referenceReason\` jelas)
- Gunakan notasi matematika LaTeX (\`$...$\` inline, \`$$...$$\` display): ${opts.includeLatex ? 'Ya' : 'Secukupnya saja'}
- Sertakan diagram Mermaid (\`flowchart\` / \`sequenceDiagram\`): ${opts.includeMermaid ? 'Ya (minimal 1 soal memakai media kind: "mermaid")' : 'Opsional'}
- Mode Open Book (\`allowOpenBook\` + \`cheatSheet\`): ${opts.allowOpenBook ? 'Ya, sertakan ringkasan rumus Markdown+LaTeX di field "cheatSheet"' : 'Tidak perlu'}

### Aturan Ketat Skema JSON (WAJIB DIPATUHI)
1. **JANGAN PERNAH** menaruh token \`{{id_blank}}\` di dalam delimiter LaTeX \`$...$\` atau \`$$...$$\`. Contoh BENAR: \`$z^{(1)}_1$ = {{z1}}\`. Contoh SALAH: \`$z^{(1)}_1 = {{z1}}$\`.
2. Semua token \`{{id}}\` di \`template\` wajib memiliki pasangan persis di array \`blanks\`, dan sebaliknya.
3. Untuk \`blank\` bertipe \`"radio"\` atau \`"select"\`, wajib menyediakan minimal 2 \`options\` (\`{ "id", "label" }\`) dan \`answer\` harus cocok dengan salah satu \`options[].id\`.
4. Untuk \`blank\` bertipe \`"number"\`, \`answer\` wajib angka (bukan string berunit); simpan satuan di field \`"unit"\` dan jangan ulangi satuan di teks \`template\`.
5. Setiap soal \`"true_false"\` wajib memiliki \`"referenceReason"\` non-kosong.
6. Sertakan \`"explanation"\` dan (untuk soal hitungan) \`"workedSteps": string[]\` agar pembahasan lengkap.

### Format JSON Target
\`\`\`json
{
  "id": "${slugHint}",
  "course": "${opts.courseCode}",
  "section": "${opts.section}",
  "title": "${opts.section.toUpperCase()} ${opts.courseCode} — <Judul Paket>",
  "description": "<Deskripsi singkat 1-2 kalimat>",
  "suggestedMinutes": ${opts.suggestedMinutes},
  "topics": ["<Topik 1>", "<Topik 2>"],
  "difficulty": "${opts.difficulty}",
  "allowOpenBook": ${opts.allowOpenBook},
  ${opts.allowOpenBook ? '"cheatSheet": "### Rumus Penting\\n- ...",\n  ' : ''}"questions": [
    {
      "id": "q1",
      "type": "fill_in_group",
      "points": 25,
      "topic": "<Topik>",
      "difficulty": "${opts.difficulty}",
      "stem": "<Deskripsi kasus / data soal dengan Markdown & LaTeX>",
      "template": "#### Bagian A\\n- Nilai $x$ = {{x_val}}\\n- Metode paling tepat: {{metode}}",
      "blanks": [
        { "id": "x_val", "inputType": "number", "answer": 0.75, "decimals": 3, "tolerance": 0.002, "unit": "ms", "weight": 1 },
        {
          "id": "metode",
          "inputType": "radio",
          "answer": "opt1",
          "options": [
            { "id": "opt1", "label": "Opsi A" },
            { "id": "opt2", "label": "Opsi B" }
          ],
          "weight": 1
        }
      ],
      "explanation": "<Penjelasan ringkas>",
      "workedSteps": ["Langkah 1...", "Langkah 2..."]
    },
    {
      "id": "q2",
      "type": "multiple_choice",
      "points": 15,
      "topic": "<Topik>",
      "difficulty": "medium",
      "stem": "<Pertanyaan pilihan ganda>",
      "options": [
        { "id": "a", "text": "<Opsi A>" },
        { "id": "b", "text": "<Opsi B>" },
        { "id": "c", "text": "<Opsi C>" },
        { "id": "d", "text": "<Opsi D>" }
      ],
      "correctOptionIds": ["b"],
      "explanation": "<Pembahasan>"
    },
    {
      "id": "q3",
      "type": "true_false",
      "points": 10,
      "topic": "<Topik>",
      "difficulty": "medium",
      "stem": "<Pernyataan Benar/Salah>",
      "correctAnswer": false,
      "referenceReason": "Salah. <Alasan ilmiah yang benar>",
      "explanation": "<Pembahasan tambahan>"
    }
  ]
}
\`\`\``
}
