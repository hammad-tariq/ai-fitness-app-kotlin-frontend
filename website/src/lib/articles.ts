import fs from "node:fs";
import path from "node:path";
import matter from "gray-matter";
import { Lexer, Marked, type Token, type Tokens } from "marked";

/**
 * Articles live as Markdown files in content/articles/<slug>.md. The same files feed the
 * website pages and the JSON feed the apps read (/api/v1/articles.json), so an article is
 * written once and shows up in both places.
 */

export const articleThemes = ["steps", "strength", "sleep", "nutrition", "mindset"] as const;
export type ArticleTheme = (typeof articleThemes)[number];

/** A piece of an article in a form the apps can draw natively, without a web view. */
export type ArticleBlock =
  | { type: "heading"; level: 2 | 3; id: string; text: string }
  | { type: "paragraph"; text: string; markdown: string }
  | { type: "list"; ordered: boolean; items: { text: string; markdown: string }[] }
  | { type: "quote"; text: string; markdown: string }
  | { type: "table"; header: string[]; rows: string[][] };

export type ArticleSummary = {
  slug: string;
  title: string;
  description: string;
  category: string;
  theme: ArticleTheme;
  tags: string[];
  author: string;
  publishedAt: string;
  updatedAt: string;
  readingMinutes: number;
  cover: { src: string; alt: string; width: number; height: number };
};

export type Article = ArticleSummary & {
  markdown: string;
  html: string;
  headings: { id: string; text: string; level: 2 | 3 }[];
  blocks: ArticleBlock[];
};

const articlesDir = path.join(process.cwd(), "content", "articles");

export function slugify(text: string): string {
  return text
    .toLowerCase()
    .normalize("NFKD")
    .replace(/[̀-ͯ]/g, "")
    .replace(/&/g, " and ")
    .replace(/[^a-z0-9]+/g, "-")
    .replace(/^-+|-+$/g, "");
}

/** Inline Markdown to plain text ("**Rest** days" -> "Rest days"). */
function plain(tokens: Token[] | undefined, fallback = ""): string {
  if (!tokens) return fallback;
  return tokens
    .map((t) => {
      if ("tokens" in t && t.tokens) return plain(t.tokens);
      if (t.type === "br") return "\n";
      return "text" in t ? (t as Tokens.Text).text : "";
    })
    .join("")
    .replace(/&amp;/g, "&")
    .replace(/&quot;/g, '"')
    .replace(/&#39;/g, "'");
}

function toBlocks(tokens: Token[]): ArticleBlock[] {
  const blocks: ArticleBlock[] = [];
  for (const token of tokens) {
    switch (token.type) {
      case "heading": {
        const h = token as Tokens.Heading;
        if (h.depth === 2 || h.depth === 3) {
          const text = plain(h.tokens, h.text);
          blocks.push({ type: "heading", level: h.depth, id: slugify(text), text });
        }
        break;
      }
      case "paragraph": {
        const p = token as Tokens.Paragraph;
        blocks.push({ type: "paragraph", text: plain(p.tokens, p.text), markdown: p.text });
        break;
      }
      case "list": {
        const l = token as Tokens.List;
        blocks.push({
          type: "list",
          ordered: l.ordered,
          items: l.items.map((item) => ({ text: plain(item.tokens, item.text).trim(), markdown: item.text.trim() })),
        });
        break;
      }
      case "blockquote": {
        const q = token as Tokens.Blockquote;
        blocks.push({ type: "quote", text: plain(q.tokens, q.text).trim(), markdown: q.text.trim() });
        break;
      }
      case "table": {
        const t = token as Tokens.Table;
        blocks.push({
          type: "table",
          header: t.header.map((cell) => plain(cell.tokens, cell.text)),
          rows: t.rows.map((row) => row.map((cell) => plain(cell.tokens, cell.text))),
        });
        break;
      }
    }
  }
  return blocks;
}

const markdown = new Marked({
  gfm: true,
  renderer: {
    heading({ tokens, depth }) {
      const inner = this.parser.parseInline(tokens);
      const id = slugify(plain(tokens));
      return `<h${depth} id="${id}">${inner}</h${depth}>\n`;
    },
    // Tables get a wrapper and per-cell labels, so they can stack into cards on phones.
    table(token) {
      const labels = token.header.map((cell) => plain(cell.tokens, cell.text).replace(/"/g, "&quot;"));
      const head = token.header.map((cell) => `<th>${this.parser.parseInline(cell.tokens)}</th>`).join("");
      const body = token.rows
        .map(
          (row) =>
            `<tr>${row.map((cell, i) => `<td data-label="${labels[i]}">${this.parser.parseInline(cell.tokens)}</td>`).join("")}</tr>`,
        )
        .join("");
      return `<div class="table-wrap"><table><thead><tr>${head}</tr></thead><tbody>${body}</tbody></table></div>\n`;
    },
    link({ href, title, tokens }) {
      const text = this.parser.parseInline(tokens);
      const external = /^https?:\/\//.test(href);
      const titleAttr = title ? ` title="${title}"` : "";
      const rel = external ? ' rel="noopener noreferrer" target="_blank"' : "";
      return `<a href="${href}"${titleAttr}${rel}>${text}</a>`;
    },
  },
});

/** Markdown to HTML with heading ids, plus the h2/h3 outline (used by the legal pages). */
export function renderMarkdown(source: string): { html: string; headings: { id: string; text: string; level: 2 | 3 }[] } {
  const headings = toBlocks(Lexer.lex(source, { gfm: true }))
    .filter((b): b is Extract<ArticleBlock, { type: "heading" }> => b.type === "heading")
    .map(({ id, text, level }) => ({ id, text, level }));
  return { html: markdown.parse(source, { async: false }) as string, headings };
}

type FrontMatter = {
  title: string;
  description: string;
  category: string;
  theme: ArticleTheme;
  tags?: string[];
  author?: string;
  publishedAt: string;
  updatedAt?: string;
  coverAlt?: string;
};

function readArticle(file: string): Article {
  const slug = file.replace(/\.md$/, "");
  const raw = fs.readFileSync(path.join(articlesDir, file), "utf8");
  const { data, content } = matter(raw);
  const fm = data as FrontMatter;
  for (const key of ["title", "description", "category", "theme", "publishedAt"] as const) {
    if (!fm[key]) throw new Error(`content/articles/${file}: front matter is missing "${key}"`);
  }
  if (!articleThemes.includes(fm.theme)) {
    throw new Error(`content/articles/${file}: theme must be one of ${articleThemes.join(", ")}`);
  }
  // gray-matter turns unquoted YAML dates into Date objects.
  const iso = (value: unknown) => (value instanceof Date ? value.toISOString().slice(0, 10) : String(value));
  const tokens = Lexer.lex(content, { gfm: true });
  const blocks = toBlocks(tokens);
  const words = content.split(/\s+/).filter(Boolean).length;

  return {
    slug,
    title: fm.title,
    description: fm.description,
    category: fm.category,
    theme: fm.theme,
    tags: fm.tags ?? [],
    author: fm.author ?? "AI Fitness Team",
    publishedAt: iso(fm.publishedAt),
    updatedAt: iso(fm.updatedAt ?? fm.publishedAt),
    readingMinutes: Math.max(1, Math.round(words / 220)),
    cover: {
      src: `/images/articles/${slug}.webp`,
      alt: fm.coverAlt ?? fm.title,
      width: 1200,
      height: 675,
    },
    markdown: content.trim(),
    html: markdown.parse(content, { async: false }) as string,
    headings: blocks
      .filter((b): b is Extract<ArticleBlock, { type: "heading" }> => b.type === "heading")
      .map(({ id, text, level }) => ({ id, text, level })),
    blocks,
  };
}

let cache: Article[] | null = null;

/** Newest first. */
export function getArticles(): Article[] {
  if (!cache) {
    cache = fs
      .readdirSync(articlesDir)
      .filter((f) => f.endsWith(".md"))
      .map(readArticle)
      .sort((a, b) => b.publishedAt.localeCompare(a.publishedAt) || a.title.localeCompare(b.title));
  }
  return cache;
}

export function getArticle(slug: string): Article | undefined {
  return getArticles().find((a) => a.slug === slug);
}

export function summarize(article: Article): ArticleSummary {
  const { slug, title, description, category, theme, tags, author, publishedAt, updatedAt, readingMinutes, cover } = article;
  return { slug, title, description, category, theme, tags, author, publishedAt, updatedAt, readingMinutes, cover };
}
