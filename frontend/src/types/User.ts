// Mirrors the backend's UserResponse. imageUrl and bio are null until the member sets them.
export interface UserResponse {
    id: number;
    username: string;
    createdAt: string;
    imageUrl: string | null;
    bio: string | null;
}
