import { HttpErrorResponse } from '@angular/common/http';
import { Component, computed, inject, input, signal } from '@angular/core';
import { toObservable } from '@angular/core/rxjs-interop';
import { FormArray, FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { Router, RouterLink } from '@angular/router';
import { EMPTY, Observable, switchMap } from 'rxjs';
import { CodePreview } from '../shared/code-preview';
import {
  ChallengeApi,
  ChallengeContent,
  ChallengeDetail,
  ChallengeInput,
  ChallengeType,
  CheckResult,
  CodeOutputContent,
  MultipleChoiceContent,
  WorkflowAction,
} from './challenge.api';

@Component({
  selector: 'app-challenge-form',
  imports: [ReactiveFormsModule, RouterLink, CodePreview],
  templateUrl: './challenge-form.html',
  styleUrl: './admin.scss',
})
export class ChallengeForm {
  private readonly fb = inject(FormBuilder);
  private readonly api = inject(ChallengeApi);
  private readonly router = inject(Router);

  /** Route parameter; absent when creating a new challenge. */
  readonly id = input<string>();

  protected readonly challenge = signal<ChallengeDetail | null>(null);
  protected readonly busy = signal(false);
  protected readonly message = signal<string | null>(null);
  protected readonly error = signal<string | null>(null);
  protected readonly problems = signal<string[]>([]);
  protected readonly checkResult = signal<CheckResult | null>(null);

  protected readonly form = this.fb.nonNullable.group({
    title: ['', [Validators.required, Validators.maxLength(200)]],
    category: ['', [Validators.required, Validators.minLength(2), Validators.maxLength(40)]],
    difficulty: ['EASY' as 'EASY' | 'MEDIUM' | 'HARD', Validators.required],
    type: ['MULTIPLE_CHOICE' as ChallengeType, Validators.required],
    // multiple choice
    question: [''],
    mcSnippet: [''],
    mcLanguage: [''],
    options: this.fb.nonNullable.array([this.fb.nonNullable.control(''), this.fb.nonNullable.control('')]),
    correctIndex: [0],
    // code output
    language: [''],
    languageVersion: [''],
    snippet: [''],
    expectedOutput: [''],
    // shared
    explanation: ['', Validators.required],
  });

  protected readonly type = signal<ChallengeType>('MULTIPLE_CHOICE');
  protected readonly isNew = computed(() => !this.id());
  protected readonly status = computed(() => this.challenge()?.status ?? 'DRAFT');
  /** Published or retired challenges are frozen; the server enforces this as well. */
  protected readonly editable = computed(() => this.status() === 'DRAFT' || this.status() === 'REVIEWED');

  constructor() {
    this.form.controls.type.valueChanges.subscribe((t) => this.type.set(t));

    toObservable(this.id)
      .pipe(switchMap((id) => (id ? this.api.get(id) : EMPTY)))
      .subscribe({
        next: (c) => this.load(c),
        error: () => this.error.set('Could not load this challenge.'),
      });
  }

  protected get options(): FormArray {
    return this.form.controls.options;
  }

  protected optionValues(): string[] {
    return this.form.controls.options.getRawValue();
  }

  protected addOption(): void {
    if (this.options.length < 6) this.form.controls.options.push(this.fb.nonNullable.control(''));
  }

  protected removeOption(index: number): void {
    if (this.options.length <= 2) return;
    this.form.controls.options.removeAt(index);
    const correct = this.form.controls.correctIndex.value;
    if (correct >= this.options.length || correct > index) {
      this.form.controls.correctIndex.setValue(Math.max(0, correct - 1));
    }
  }

  protected save(): void {
    if (this.form.invalid) {
      this.form.markAllAsTouched();
      return;
    }
    const input = this.toInput();
    const id = this.id();
    this.run(id ? this.api.update(id, input) : this.api.create(input), (saved) => {
      if (!id) {
        void this.router.navigate(['/admin/challenges', saved.id]);
      } else {
        this.load(saved);
        this.message.set('Saved.');
      }
    });
  }

  protected transition(action: WorkflowAction): void {
    const id = this.id();
    if (!id) return;
    this.run(this.api.transition(id, action), (c) => {
      this.load(c);
      this.message.set(`Challenge is now ${c.status}.`);
    });
  }

  protected remove(): void {
    const id = this.id();
    if (!id || !confirm('Delete this draft? This cannot be undone.')) return;
    this.run(this.api.delete(id), () => void this.router.navigate(['/admin/challenges']));
  }

  protected check(answer: string): void {
    const id = this.id();
    if (!id) return;
    this.api.check(id, answer).subscribe({
      next: (r) => this.checkResult.set(r),
      error: (e: HttpErrorResponse) => this.fail(e),
    });
  }

  private run<T>(request: Observable<T>, done: (value: T) => void): void {
    this.busy.set(true);
    this.message.set(null);
    this.error.set(null);
    this.problems.set([]);
    request.subscribe({
      next: (v) => {
        this.busy.set(false);
        done(v);
      },
      error: (e: HttpErrorResponse) => {
        this.busy.set(false);
        this.fail(e);
      },
    });
  }

  private fail(e: HttpErrorResponse): void {
    this.error.set(e.error?.detail ?? 'Something went wrong. Try again.');
    this.problems.set(Array.isArray(e.error?.problems) ? e.error.problems : []);
  }

  private toInput(): ChallengeInput {
    const v = this.form.getRawValue();
    let content: ChallengeContent;
    if (v.type === 'MULTIPLE_CHOICE') {
      const mc: MultipleChoiceContent = {
        question: v.question,
        options: v.options,
        correctIndex: v.correctIndex,
        explanation: v.explanation,
      };
      if (v.mcSnippet.trim()) mc.snippet = v.mcSnippet;
      if (v.mcLanguage.trim()) mc.language = v.mcLanguage.trim();
      content = mc;
    } else {
      const co: CodeOutputContent = {
        language: v.language.trim(),
        languageVersion: v.languageVersion.trim(),
        snippet: v.snippet,
        expectedOutput: v.expectedOutput,
        explanation: v.explanation,
      };
      content = co;
    }
    return { title: v.title, category: v.category, difficulty: v.difficulty, type: v.type, content };
  }

  private load(c: ChallengeDetail): void {
    this.challenge.set(c);
    this.checkResult.set(null);
    this.type.set(c.type);
    this.form.controls.options.clear();

    const base = { title: c.title, category: c.category, difficulty: c.difficulty, type: c.type };
    if (c.type === 'MULTIPLE_CHOICE') {
      const mc = c.content as MultipleChoiceContent;
      mc.options.forEach((o) => this.form.controls.options.push(this.fb.nonNullable.control(o)));
      this.form.patchValue({
        ...base,
        question: mc.question,
        mcSnippet: mc.snippet ?? '',
        mcLanguage: mc.language ?? '',
        correctIndex: mc.correctIndex,
        explanation: mc.explanation,
      });
    } else {
      const co = c.content as CodeOutputContent;
      this.form.controls.options.push(this.fb.nonNullable.control(''));
      this.form.controls.options.push(this.fb.nonNullable.control(''));
      this.form.patchValue({
        ...base,
        language: co.language,
        languageVersion: co.languageVersion,
        snippet: co.snippet,
        expectedOutput: co.expectedOutput,
        explanation: co.explanation,
      });
    }
    if (this.editable()) this.form.enable({ emitEvent: false });
    else this.form.disable({ emitEvent: false });
  }
}
